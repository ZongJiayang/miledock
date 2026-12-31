package com.miledock.module.appbackend.service.data.endpoint;

import com.miledock.module.appbackend.enums.AppDataErrors;
import com.miledock.module.appbackend.enums.ComputeOp;
import com.miledock.module.appbackend.enums.DataFieldType;
import com.miledock.module.appbackend.enums.FilterOperator;
import com.miledock.module.appbackend.enums.SortRule;
import com.miledock.module.appbackend.framework.DataContext;
import com.miledock.module.appbackend.service.data.DataService;
import com.miledock.module.appbackend.service.data.model.AggregateCommand;
import com.miledock.module.appbackend.service.data.model.DataValidationException;
import com.miledock.module.appbackend.service.data.model.DeleteCommand;
import com.miledock.module.appbackend.service.data.model.FieldDef;
import com.miledock.module.appbackend.service.data.model.IndexDef;
import com.miledock.module.appbackend.service.data.model.InsertResult;
import com.miledock.module.appbackend.service.data.model.PageResult;
import com.miledock.module.appbackend.service.data.model.QueryCondition;
import com.miledock.module.appbackend.service.data.model.TableSchema;
import com.miledock.module.appbackend.service.data.model.UpdateCommand;
import com.miledock.framework.common.exception.ErrorCode;
import com.miledock.framework.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 声明式接口执行器：只依据已解析的受控执行计划调度统一数据服务，
 * 不从请求中读取表名、字段名、排序表达式或 SQL 片段。
 */
@Component
@RequiredArgsConstructor
public class EndpointExecutor {
    private static final JsonNodeFactory NODES = JsonNodeFactory.instance;
    private static final int MAX_BATCH_IDS = 50;
    /** 除法结果最大精度与小数位，避免金额计算丢失精度或无限小数。 */
    private static final MathContext DIV_CONTEXT = new MathContext(24, RoundingMode.HALF_UP);
    private static final int DIV_SCALE = 6;

    private final DataService data;

    /** 按执行计划执行接口并返回结构化结果。 */
    public ObjectNode execute(DataContext context, ResolvedEndpoint endpoint, JsonNode request) {
        if (request == null || request.isNull()) {
            request = NODES.objectNode();
        }
        if (!request.isObject()) {
            throw fieldError("data", "必须是 JSON 对象");
        }
        return switch (endpoint.op()) {
            case INSERT_MANY -> insertMany(context, endpoint, request);
            case FIND -> find(context, endpoint, request);
            case UPDATE -> update(context, endpoint, request);
            case DELETE -> delete(context, endpoint, request);
            case AGGREGATE -> aggregate(context, endpoint, request);
        };
    }

    private ObjectNode insertMany(DataContext context, ResolvedEndpoint endpoint, JsonNode request) {
        EndpointPlan.InsertManyPlan plan = endpoint.plan().insertMany();
        for (String key : request.propertyNames()) {
            if (!key.equals(plan.inputField())) {
                throw fieldError(key, "不是该接口允许的入参");
            }
        }
        JsonNode rows = request.get(plan.inputField());
        if (rows == null || !rows.isArray() || rows.isEmpty()) {
            throw fieldError(plan.inputField(), "必须是非空数组");
        }
        if (rows.size() > plan.maxRows()) {
            throw new ServiceException(AppDataErrors.LIMIT_EXCEEDED);
        }
        Set<String> allow = new HashSet<>(plan.allowFields());
        List<JsonNode> records = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            JsonNode row = rows.get(i);
            String prefix = plan.inputField() + "[" + i + "]";
            if (row == null || !row.isObject()) {
                throw fieldError(prefix, "必须是 JSON 对象");
            }
            // 1. 只提取白名单字段，未知字段直接拒绝，避免调用方误传数据被静默忽略。
            ObjectNode merged = NODES.objectNode();
            for (String key : row.propertyNames()) {
                if (!allow.contains(key)) {
                    throw fieldError(prefix + "." + key, "不是该接口允许写入的字段");
                }
                merged.set(key, row.get(key));
            }
            // 2. 填充服务端默认值，默认值不覆盖调用方传入的字段。
            for (Map.Entry<String, JsonNode> entry : plan.defaults().entrySet()) {
                if (!merged.has(entry.getKey()) || FieldDef.isBlank(merged.get(entry.getKey()))) {
                    if (entry.getValue() != null && !entry.getValue().isNull()) {
                        merged.set(entry.getKey(), entry.getValue());
                    }
                }
            }
            // 3. 按依赖顺序执行白名单计算规则，使用 BigDecimal 避免浮点误差。
            for (Map.Entry<String, EndpointPlan.Expr> entry : plan.computed().entrySet()) {
                BigDecimal value = evaluate(entry.getValue(), merged, endpoint.schema(), prefix + "." + entry.getKey());
                FieldDef target = endpoint.schema().field(entry.getKey());
                JsonNode jsonValue = normalizeComputed(value, target, prefix + "." + entry.getKey());
                merged.set(entry.getKey(), jsonValue);
            }
            // 4. 使用 Schema 校验每条记录并规范化写入正文。
            Map<String, Object> values = endpoint.schema().validateRecord(merged, prefix);
            records.add(endpoint.schema().toRecordJson(values));
        }
        InsertResult result = data.insert(context, endpoint.tableCode(), records);
        ObjectNode response = NODES.objectNode();
        response.put("insertedCount", result.insertedCount());
        ArrayNode ids = response.putArray("ids");
        for (String id : result.ids()) {
            ids.add(id);
        }
        return response;
    }

    private ObjectNode find(DataContext context, ResolvedEndpoint endpoint, JsonNode request) {
        EndpointPlan.FindPlan plan = endpoint.plan().find();
        Set<String> allowed = new HashSet<>();
        allowed.add("page");
        allowed.add("pageSize");
        for (EndpointPlan.FilterDef filter : plan.filters()) {
            allowed.add(filter.param());
        }
        rejectUnknown(request, allowed);
        List<QueryCondition.FilterSpec> filters = buildFilters(endpoint.schema(), plan.filters(), request);
        int page = intParam(request, "page", 1, 1, 100000, false);
        int pageSize = intParam(request, "pageSize", plan.defaultPageSize(), 1, plan.maxPageSize(), true);
        String sort = plan.sort() == SortRule.ID_ASC ? "ID_ASC" : "ID_DESC";
        PageResult result = data.find(context, endpoint.tableCode(),
                new QueryCondition(filters, page, pageSize, sort), plan.select());
        ObjectNode response = NODES.objectNode();
        response.set("list", result.list());
        response.put("total", result.total());
        response.put("page", result.page());
        response.put("pageSize", result.pageSize());
        return response;
    }

    private ObjectNode update(DataContext context, ResolvedEndpoint endpoint, JsonNode request) {
        rejectUnknown(request, Set.of("ids", "patch"));
        List<Long> ids = parseIds(request.get("ids"));
        JsonNode patchNode = request.get("patch");
        if (patchNode == null || !patchNode.isObject() || patchNode.isEmpty()) {
            throw fieldError("patch", "必须是非空对象");
        }
        List<String> allowFields = endpoint.plan().updateAllowFields();
        UpdateCommand command = new UpdateCommand().ids(ids);
        for (String key : patchNode.propertyNames()) {
            if (!allowFields.contains(key)) {
                throw fieldError("patch." + key, "不在允许更新的字段中");
            }
            command.set(key, patchNode.get(key));
        }
        int updated = data.update(context, endpoint.tableCode(), command, allowFields);
        ObjectNode response = NODES.objectNode();
        response.put("updatedCount", updated);
        return response;
    }

    private ObjectNode delete(DataContext context, ResolvedEndpoint endpoint, JsonNode request) {
        rejectUnknown(request, Set.of("ids"));
        List<Long> ids = parseIds(request.get("ids"));
        int deleted = data.delete(context, endpoint.tableCode(), new DeleteCommand(ids));
        ObjectNode response = NODES.objectNode();
        response.put("deletedCount", deleted);
        return response;
    }

    private ObjectNode aggregate(DataContext context, ResolvedEndpoint endpoint, JsonNode request) {
        EndpointPlan.AggregatePlan plan = endpoint.plan().aggregate();
        Set<String> allowed = new HashSet<>();
        for (EndpointPlan.FilterDef filter : plan.filters()) {
            allowed.add(filter.param());
        }
        rejectUnknown(request, allowed);
        List<QueryCondition.FilterSpec> filters = buildFilters(endpoint.schema(), plan.filters(), request);
        List<AggregateCommand.Metric> metrics = new ArrayList<>();
        for (EndpointPlan.MetricDef metric : plan.metrics()) {
            metrics.add(new AggregateCommand.Metric(metric.alias(), metric.func(), metric.field()));
        }
        Map<String, JsonNode> result = data.aggregate(context, endpoint.tableCode(), new AggregateCommand(filters, metrics));
        ObjectNode response = NODES.objectNode();
        for (Map.Entry<String, JsonNode> entry : result.entrySet()) {
            response.set(entry.getKey(), entry.getValue());
        }
        return response;
    }

    /** 按配置解析过滤参数，未传且非必填的条件忽略，非法值返回字段级校验错误。 */
    private List<QueryCondition.FilterSpec> buildFilters(TableSchema schema, List<EndpointPlan.FilterDef> defs,
                                                         JsonNode request) {
        List<QueryCondition.FilterSpec> filters = new ArrayList<>();
        for (EndpointPlan.FilterDef def : defs) {
            JsonNode raw = request.get(def.param());
            if (raw == null || raw.isNull() || (raw.isString() && raw.stringValue().isEmpty())) {
                if (def.required()) {
                    throw fieldError(def.param(), "不能为空");
                }
                continue;
            }
            IndexDef index = schema.index(def.index());
            if (index == null) {
                throw new ServiceException(AppDataErrors.VALIDATION_ERROR);
            }
            FieldDef.TypedValue typed = FieldDef.parseIndexValue(index.type(), raw, def.param());
            filters.add(QueryCondition.FilterSpec.of(index.code(), def.operator(), typed));
        }
        return filters;
    }

    private BigDecimal evaluate(EndpointPlan.Expr expr, ObjectNode row, TableSchema schema, String path) {
        List<BigDecimal> values = new ArrayList<>();
        for (EndpointPlan.Operand operand : expr.operands()) {
            if (operand.constant() != null) {
                values.add(operand.constant());
            } else if (operand.nested() != null) {
                values.add(evaluate(operand.nested(), row, schema, path));
            } else {
                JsonNode raw = row.get(operand.field());
                if (raw == null || raw.isNull()) {
                    throw fieldError(path, "计算依赖字段缺失：" + operand.field());
                }
                if (!raw.isNumber()) {
                    throw fieldError(path, "计算只能使用数值字段：" + operand.field());
                }
                values.add(raw.decimalValue());
            }
        }
        ComputeOp op = expr.op();
        if (op == ComputeOp.DIV) {
            // 连续除法从左到右计算，除零必须返回明确字段错误。
            BigDecimal result = values.get(0);
            for (int i = 1; i < values.size(); i++) {
                BigDecimal divisor = values.get(i);
                if (divisor.compareTo(BigDecimal.ZERO) == 0) {
                    throw fieldError(path, "除数不能为 0");
                }
                result = result.divide(divisor, DIV_CONTEXT).setScale(DIV_SCALE, RoundingMode.HALF_UP)
                        .stripTrailingZeros();
            }
            return result;
        }
        BigDecimal result = values.get(0);
        for (int i = 1; i < values.size(); i++) {
            BigDecimal value = values.get(i);
            result = switch (op) {
                case ADD -> result.add(value);
                case SUB -> result.subtract(value);
                case MUL -> result.multiply(value);
                default -> throw new ServiceException(AppDataErrors.VALIDATION_ERROR);
            };
        }
        return result;
    }

    /** 将计算结果转换为目标字段类型对应的 JSON 值，整数类型必须整除。 */
    private JsonNode normalizeComputed(BigDecimal value, FieldDef target, String path) {
        if (value.precision() - value.scale() > 18 || value.scale() > 6) {
            throw fieldError(path, "计算结果超出支持范围");
        }
        BigDecimal normalized = value.stripTrailingZeros();
        if (target.type() == DataFieldType.INTEGER) {
            if (normalized.scale() > 0) {
                throw fieldError(path, "计算结果必须是整数");
            }
            try {
                return NODES.numberNode(normalized.toBigIntegerExact().longValueExact());
            } catch (ArithmeticException ex) {
                throw fieldError(path, "计算结果超出支持范围");
            }
        }
        return NODES.numberNode(normalized);
    }

    /** 解析 1～50 个正整数记录 ID，兼容字符串与数字，拒绝其他形状。 */
    private List<Long> parseIds(JsonNode node) {
        if (node == null || !node.isArray() || node.isEmpty()) {
            throw fieldError("ids", "必须是非空数组");
        }
        if (node.size() > MAX_BATCH_IDS) {
            throw new ServiceException(AppDataErrors.LIMIT_EXCEEDED);
        }
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < node.size(); i++) {
            JsonNode item = node.get(i);
            long value;
            if (item.isString()) {
                String text = item.stringValue();
                if (!text.matches("[1-9][0-9]{0,18}")) {
                    throw fieldError("ids[" + i + "]", "记录 ID 格式不合法");
                }
                try {
                    value = Long.parseLong(text);
                } catch (NumberFormatException ex) {
                    throw fieldError("ids[" + i + "]", "记录 ID 超出范围");
                }
            } else if (item.isNumber()) {
                BigDecimal decimal = item.decimalValue();
                if (decimal.stripTrailingZeros().scale() > 0) {
                    throw fieldError("ids[" + i + "]", "记录 ID 必须是整数");
                }
                try {
                    value = decimal.toBigIntegerExact().longValueExact();
                } catch (ArithmeticException ex) {
                    throw fieldError("ids[" + i + "]", "记录 ID 超出范围");
                }
                if (value <= 0) {
                    throw fieldError("ids[" + i + "]", "记录 ID 必须为正整数");
                }
            } else {
                throw fieldError("ids[" + i + "]", "记录 ID 格式不合法");
            }
            if (ids.contains(value)) {
                throw fieldError("ids[" + i + "]", "记录 ID 重复");
            }
            ids.add(value);
        }
        return ids;
    }

    private int intParam(JsonNode request, String field, int fallback, int min, int max, boolean capped) {
        JsonNode value = request.get(field);
        if (value == null || value.isNull()) {
            return fallback;
        }
        if (!value.isNumber()) {
            throw fieldError(field, "必须是整数");
        }
        BigDecimal decimal = value.decimalValue();
        if (decimal.stripTrailingZeros().scale() > 0) {
            throw fieldError(field, "必须是整数");
        }
        int result;
        try {
            result = decimal.toBigIntegerExact().intValueExact();
        } catch (ArithmeticException ex) {
            throw new ServiceException(AppDataErrors.LIMIT_EXCEEDED);
        }
        if (result < min) {
            throw fieldError(field, "不能小于 " + min);
        }
        if (result > max) {
            throw new ServiceException(AppDataErrors.LIMIT_EXCEEDED);
        }
        return result;
    }

    private void rejectUnknown(JsonNode request, Set<String> allowed) {
        for (String key : request.propertyNames()) {
            if (!allowed.contains(key)) {
                throw fieldError(key, "不是该接口允许的入参");
            }
        }
    }

    private ServiceException fieldError(String field, String detail) {
        return new DataValidationException(field, detail);
    }
}
