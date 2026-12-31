package com.miledock.module.appbackend.service.data.endpoint;

import com.miledock.module.appbackend.enums.AggregateFunc;
import com.miledock.module.appbackend.enums.AppDataErrors;
import com.miledock.module.appbackend.enums.ComputeOp;
import com.miledock.module.appbackend.enums.DataFieldType;
import com.miledock.module.appbackend.enums.EndpointOp;
import com.miledock.module.appbackend.enums.FilterOperator;
import com.miledock.module.appbackend.enums.SortRule;
import com.miledock.module.appbackend.service.data.model.DataValidationException;
import com.miledock.module.appbackend.service.data.model.FieldDef;
import com.miledock.module.appbackend.service.data.model.IndexDef;
import com.miledock.module.appbackend.service.data.model.TableSchema;
import com.miledock.framework.common.exception.ErrorCode;
import com.miledock.framework.common.exception.ServiceException;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 接口配置校验器：将草稿或发布快照解析为严格受控的执行计划。
 * 这里同时校验结构、类型、字段引用、索引引用、操作符匹配与资源限制，
 * 任何客户端输入都不参与字段名、操作符或 SQL 结构的决定。
 */
@Component
public class EndpointValidator {
    private static final Pattern ALIAS = Pattern.compile("[A-Za-z][A-Za-z0-9_]{0,31}");
    private static final Pattern PARAM = Pattern.compile("[A-Za-z][A-Za-z0-9_]{0,47}");
    private static final int MAX_EXPR_DEPTH = 4;
    private static final int MAX_EXPR_NODES = 16;
    private static final int MAX_FILTERS = 10;
    private static final int MAX_METRICS = 10;
    private static final int MAX_BATCH_ROWS = 50;
    private static final int MAX_PAGE_SIZE = 100;
    private static final int DEFAULT_PAGE_SIZE = 20;

    /** 校验接口配置并生成不可变执行计划，任何非法配置都抛出校验异常。 */
    public EndpointPlan validate(JsonNode config, EndpointOp op, TableSchema schema) {
        if (op == null || config == null || !config.isObject()) {
            throw invalid("接口配置必须是 JSON 对象");
        }
        JsonNode opNode = config.get("op");
        if (opNode != null && !opNode.isNull() && (!opNode.isString() || !op.name().equals(opNode.stringValue()))) {
            throw invalid("配置中的 op 必须与接口操作类型一致");
        }
        return switch (op) {
            case INSERT_MANY -> new EndpointPlan(op, validateInsertMany(config, schema), null, null, List.of(), false);
            case FIND -> new EndpointPlan(op, null, validateFind(config, schema), null, List.of(), false);
            case AGGREGATE -> new EndpointPlan(op, null, null, validateAggregate(config, schema), List.of(), false);
            case UPDATE -> new EndpointPlan(op, null, null, null, validateUpdate(config, schema), false);
            case DELETE -> new EndpointPlan(op, null, null, null, List.of(), true);
        };
    }

    private EndpointPlan.InsertManyPlan validateInsertMany(JsonNode config, TableSchema schema) {
        String inputField = optionalPattern(config, "inputField", PARAM, "rows");
        int maxRows = optionalInt(config, "maxRows", MAX_BATCH_ROWS, 1, MAX_BATCH_ROWS);
        List<String> allowFields = stringList(config.get("allowFields"), "allowFields", 0, schema.fields().size());
        for (String field : allowFields) {
            requireField(schema, field, "allowFields");
        }
        Map<String, JsonNode> defaults = new LinkedHashMap<>();
        JsonNode defaultsNode = config.get("defaults");
        if (defaultsNode != null && !defaultsNode.isNull()) {
            if (!defaultsNode.isObject()) {
                throw invalid("defaults 必须是对象");
            }
            for (String key : defaultsNode.propertyNames()) {
                FieldDef field = requireField(schema, key, "defaults");
                JsonNode value = defaultsNode.get(key);
                // 默认值按字段约束校验，避免服务端写入非法数据。
                if (value != null && !value.isNull()) {
                    try {
                        field.toValue(value, "defaults." + key);
                    } catch (DataValidationException ex) {
                        throw invalid("默认值不符合字段约束：" + key);
                    }
                }
                defaults.put(key, value);
            }
        }
        Map<String, EndpointPlan.Expr> computed = new LinkedHashMap<>();
        JsonNode computedNode = config.get("computed");
        if (computedNode != null && !computedNode.isNull()) {
            if (!computedNode.isObject()) {
                throw invalid("computed 必须是对象");
            }
            int[] nodeBudget = {MAX_EXPR_NODES};
            for (String target : computedNode.propertyNames()) {
                FieldDef targetField = requireField(schema, target, "computed");
                if (!targetField.type().numeric()) {
                    throw invalid("计算字段必须是数值类型：" + target);
                }
                if (allowFields.contains(target)) {
                    throw invalid("计算字段不能同时出现在 allowFields 中：" + target);
                }
                computed.put(target, parseExpr(computedNode.get(target), schema, 1, nodeBudget, "computed." + target));
            }
        }
        return new EndpointPlan.InsertManyPlan(inputField, maxRows, List.copyOf(allowFields), Map.copyOf(defaults),
                Map.copyOf(computed));
    }

    private EndpointPlan.FindPlan validateFind(JsonNode config, TableSchema schema) {
        List<String> select = stringList(config.get("select"), "select", 0, schema.fields().size());
        for (String field : select) {
            requireField(schema, field, "select");
        }
        List<EndpointPlan.FilterDef> filters = parseFilters(config.get("filters"), schema);
        int defaultPageSize = optionalInt(config, "defaultPageSize", DEFAULT_PAGE_SIZE, 1, MAX_PAGE_SIZE);
        int maxPageSize = optionalInt(config, "maxPageSize", MAX_PAGE_SIZE, 1, MAX_PAGE_SIZE);
        if (defaultPageSize > maxPageSize) {
            throw invalid("defaultPageSize 不能大于 maxPageSize");
        }
        SortRule sort = SortRule.ID_DESC;
        JsonNode sortNode = config.get("sort");
        if (sortNode != null && !sortNode.isNull()) {
            if (!sortNode.isString()) {
                throw invalid("sort 必须是枚举值");
            }
            try {
                sort = SortRule.valueOf(sortNode.stringValue());
            } catch (IllegalArgumentException ex) {
                throw invalid("不支持的排序规则");
            }
        }
        return new EndpointPlan.FindPlan(List.copyOf(select), filters, defaultPageSize, maxPageSize, sort);
    }

    private EndpointPlan.AggregatePlan validateAggregate(JsonNode config, TableSchema schema) {
        List<EndpointPlan.FilterDef> filters = parseFilters(config.get("filters"), schema);
        JsonNode metricsNode = config.get("metrics");
        if (metricsNode == null || !metricsNode.isArray() || metricsNode.isEmpty()) {
            throw invalid("metrics 不能为空");
        }
        if (metricsNode.size() > MAX_METRICS) {
            throw new ServiceException(AppDataErrors.LIMIT_EXCEEDED);
        }
        List<EndpointPlan.MetricDef> metrics = new ArrayList<>();
        List<String> aliases = new ArrayList<>();
        for (JsonNode node : metricsNode) {
            if (node == null || !node.isObject()) {
                throw invalid("指标定义必须是对象");
            }
            String alias = requirePattern(node, "alias", ALIAS);
            if (aliases.contains(alias)) {
                throw invalid("指标别名重复：" + alias);
            }
            aliases.add(alias);
            String funcText = requireText(node, "func");
            AggregateFunc func;
            try {
                func = AggregateFunc.valueOf(funcText);
            } catch (IllegalArgumentException ex) {
                throw invalid("不支持的统计函数：" + funcText);
            }
            String field = null;
            JsonNode fieldNode = node.get("field");
            if (func == AggregateFunc.COUNT) {
                if (fieldNode != null && !fieldNode.isNull()) {
                    if (!fieldNode.isString()) {
                        throw invalid("field 必须是字符串");
                    }
                    if (!fieldNode.stringValue().isBlank()) {
                        field = fieldNode.stringValue();
                    }
                }
            } else {
                field = requireText(node, "field");
                FieldDef def = requireField(schema, field, "metrics");
                if (!def.type().numeric()) {
                    throw invalid("统计字段必须是数值类型：" + field);
                }
            }
            metrics.add(new EndpointPlan.MetricDef(alias, func, field));
        }
        return new EndpointPlan.AggregatePlan(filters, List.copyOf(metrics));
    }

    private List<String> validateUpdate(JsonNode config, TableSchema schema) {
        List<String> allowFields = stringList(config.get("allowFields"), "allowFields", 1, schema.fields().size());
        for (String field : allowFields) {
            requireField(schema, field, "allowFields");
        }
        return List.copyOf(allowFields);
    }

    private List<EndpointPlan.FilterDef> parseFilters(JsonNode filtersNode, TableSchema schema) {
        if (filtersNode == null || filtersNode.isNull()) {
            return List.of();
        }
        if (!filtersNode.isArray()) {
            throw invalid("filters 必须是数组");
        }
        if (filtersNode.size() > MAX_FILTERS) {
            throw new ServiceException(AppDataErrors.LIMIT_EXCEEDED);
        }
        List<EndpointPlan.FilterDef> filters = new ArrayList<>();
        List<String> params = new ArrayList<>();
        for (JsonNode node : filtersNode) {
            if (node == null || !node.isObject()) {
                throw invalid("过滤条件必须是对象");
            }
            String param = requirePattern(node, "param", PARAM);
            if (params.contains(param)) {
                throw invalid("过滤参数重复：" + param);
            }
            params.add(param);
            String indexCode = requireText(node, "index");
            IndexDef index = schema.index(indexCode);
            if (index == null) {
                throw invalid("过滤索引不存在：" + indexCode);
            }
            String operatorText = requireText(node, "operator");
            FilterOperator operator;
            try {
                operator = FilterOperator.valueOf(operatorText);
            } catch (IllegalArgumentException ex) {
                throw invalid("不支持的过滤操作符：" + operatorText);
            }
            if (!operator.supports(index.type())) {
                throw invalid("过滤操作符与索引类型不匹配：" + indexCode);
            }
            boolean required = false;
            JsonNode requiredNode = node.get("required");
            if (requiredNode != null && !requiredNode.isNull()) {
                if (!requiredNode.isBoolean()) {
                    throw invalid("required 必须是布尔值");
                }
                required = requiredNode.booleanValue();
            }
            filters.add(new EndpointPlan.FilterDef(param, index.code(), operator, required));
        }
        return List.copyOf(filters);
    }

    private EndpointPlan.Expr parseExpr(JsonNode node, TableSchema schema, int depth, int[] budget, String path) {
        if (depth > MAX_EXPR_DEPTH) {
            throw invalid("计算表达式嵌套过深：" + path);
        }
        if (node == null || !node.isObject()) {
            throw invalid("计算规则必须是对象：" + path);
        }
        if (--budget[0] < 0) {
            throw new ServiceException(AppDataErrors.LIMIT_EXCEEDED);
        }
        String opText = requireText(node, "op");
        ComputeOp op;
        try {
            op = ComputeOp.valueOf(opText);
        } catch (IllegalArgumentException ex) {
            throw invalid("不支持的计算操作：" + opText);
        }
        JsonNode args = node.get("fields");
        if (args == null || !args.isArray() || args.size() < 2 || args.size() > 4) {
            throw invalid("计算操作数必须是 2～4 个：" + path);
        }
        List<EndpointPlan.Operand> operands = new ArrayList<>();
        for (JsonNode item : args) {
            if (item.isNumber()) {
                operands.add(EndpointPlan.Operand.constant(item.decimalValue()));
            } else if (item.isString()) {
                String name = item.stringValue();
                FieldDef field = requireField(schema, name, path);
                if (!field.type().numeric()) {
                    throw invalid("计算只能引用数值字段：" + name);
                }
                operands.add(EndpointPlan.Operand.field(name));
            } else if (item.isObject()) {
                operands.add(EndpointPlan.Operand.nested(parseExpr(item, schema, depth + 1, budget, path)));
            } else {
                throw invalid("计算操作数类型不支持：" + path);
            }
        }
        return new EndpointPlan.Expr(op, List.copyOf(operands));
    }

    private FieldDef requireField(TableSchema schema, String name, String path) {
        FieldDef field = schema.field(name);
        if (field == null) {
            throw invalid("字段不存在：" + path + "." + name);
        }
        return field;
    }

    private List<String> stringList(JsonNode node, String path, int min, int max) {
        if (node == null || node.isNull()) {
            if (min > 0) {
                throw invalid(path + " 不能为空");
            }
            return List.of();
        }
        if (!node.isArray()) {
            throw invalid(path + " 必须是字符串数组");
        }
        if (node.size() < min || node.size() > max) {
            throw new ServiceException(AppDataErrors.LIMIT_EXCEEDED);
        }
        List<String> values = new ArrayList<>();
        for (JsonNode item : node) {
            if (!item.isString() || item.stringValue().isBlank()) {
                throw invalid(path + " 只能包含非空字符串");
            }
            String value = item.stringValue();
            if (values.contains(value)) {
                throw invalid(path + " 存在重复项：" + value);
            }
            values.add(value);
        }
        return values;
    }

    private String optionalPattern(JsonNode node, String field, Pattern pattern, String fallback) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return fallback;
        }
        if (!value.isString() || !pattern.matcher(value.stringValue()).matches()) {
            throw invalid(field + " 格式不合法");
        }
        return value.stringValue();
    }

    private int optionalInt(JsonNode node, String field, int fallback, int min, int max) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return fallback;
        }
        if (!value.isNumber()) {
            throw invalid(field + " 必须是整数");
        }
        BigDecimal number = value.decimalValue();
        if (number.stripTrailingZeros().scale() > 0) {
            throw invalid(field + " 必须是整数");
        }
        int result;
        try {
            result = number.toBigIntegerExact().intValueExact();
        } catch (ArithmeticException ex) {
            throw invalid(field + " 超出范围");
        }
        if (result < min || result > max) {
            throw new ServiceException(AppDataErrors.LIMIT_EXCEEDED);
        }
        return result;
    }

    private String requirePattern(JsonNode node, String field, Pattern pattern) {
        String value = requireText(node, field);
        if (!pattern.matcher(value).matches()) {
            throw invalid(field + " 格式不合法");
        }
        return value;
    }

    private String requireText(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || !value.isString() || value.stringValue().isBlank()) {
            throw invalid("缺少必要配置：" + field);
        }
        return value.stringValue().strip();
    }

    private ServiceException invalid(String message) {
        return new ServiceException(new ErrorCode(AppDataErrors.VALIDATION_ERROR.code(), message));
    }
}
