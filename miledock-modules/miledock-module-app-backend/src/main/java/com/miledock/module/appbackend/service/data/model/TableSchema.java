package com.miledock.module.appbackend.service.data.model;

import com.miledock.module.appbackend.enums.AppDataErrors;
import com.miledock.module.appbackend.enums.DataFieldType;
import com.miledock.module.appbackend.enums.IndexValueType;
import com.miledock.framework.common.exception.ServiceException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** 虚拟表轻量级 Schema 模型，负责导入解析与结构校验。 */
public final class TableSchema {
    public static final int MAX_FIELDS = 50;
    public static final int MAX_INDEXES = 5;
    public static final int MAX_SCHEMA_BYTES = 32 * 1024;
    public static final int MAX_STRING_LENGTH = 4000;
    public static final Pattern TABLE_CODE = Pattern.compile("^[a-z][A-Za-z0-9]{0,47}$");
    public static final Pattern FIELD_NAME = Pattern.compile("^[a-z][A-Za-z0-9]{0,47}$");
    public static final Pattern INDEX_CODE = Pattern.compile("^[a-z][A-Za-z0-9]{0,47}$");
    private static final Set<String> RESERVED_FIELDS = Set.of(
            "id", "appId", "tableId", "env", "creator", "createTime", "updater", "updateTime", "deleted",
            "createBy", "updateBy", "isDelete");

    private static final JsonNodeFactory NODES = JsonNodeFactory.instance;

    private final String tableCode;
    private final String name;
    private final List<FieldDef> fields;
    private final List<IndexDef> indexes;
    private final Map<String, FieldDef> fieldByName;
    private final Map<String, IndexDef> indexByCode;

    private TableSchema(String tableCode, String name, List<FieldDef> fields, List<IndexDef> indexes) {
        this.tableCode = tableCode;
        this.name = name;
        this.fields = List.copyOf(fields);
        this.indexes = List.copyOf(indexes);
        this.fieldByName = FieldDef.indexByName(fields);
        Map<String, IndexDef> byCode = new LinkedHashMap<>();
        for (IndexDef index : indexes) {
            byCode.put(index.code(), index);
        }
        this.indexByCode = Map.copyOf(byCode);
    }

    /** 解析并校验导入的 Schema JSON。 */
    public static TableSchema parse(JsonNode root, String defaultName) {
        if (root == null || !root.isObject()) {
            throw new ServiceException(AppDataErrors.VALIDATION_ERROR);
        }
        byte[] bytes = root.toString().getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_SCHEMA_BYTES) {
            throw new ServiceException(AppDataErrors.LIMIT_EXCEEDED);
        }
        String tableCode = requireText(root, "tableCode");
        if (!TABLE_CODE.matcher(tableCode).matches()) {
            throw new ServiceException(new com.miledock.framework.common.exception.ErrorCode(
                    AppDataErrors.VALIDATION_ERROR.code(), "表标识格式不合法"));
        }
        String name = textOrNull(root, "name");
        if (name == null) {
            name = defaultName == null ? tableCode : defaultName;
        }
        if (name.codePointCount(0, name.length()) > 80) {
            throw new ServiceException(new com.miledock.framework.common.exception.ErrorCode(
                    AppDataErrors.VALIDATION_ERROR.code(), "表名称最多 80 个字符"));
        }
        JsonNode fieldsNode = root.get("fields");
        if (fieldsNode == null || !fieldsNode.isArray() || fieldsNode.isEmpty()) {
            throw new ServiceException(new com.miledock.framework.common.exception.ErrorCode(
                    AppDataErrors.VALIDATION_ERROR.code(), "字段列表不能为空"));
        }
        if (fieldsNode.size() > MAX_FIELDS) {
            throw new ServiceException(AppDataErrors.LIMIT_EXCEEDED);
        }
        List<FieldDef> fields = new ArrayList<>();
        Set<String> names = new HashSet<>();
        for (JsonNode node : fieldsNode) {
            FieldDef field = parseField(node);
            if (!names.add(field.name())) {
                throw new ServiceException(new com.miledock.framework.common.exception.ErrorCode(
                        AppDataErrors.VALIDATION_ERROR.code(), "字段名重复：" + field.name()));
            }
            fields.add(field);
        }
        Map<String, FieldDef> fieldMap = FieldDef.indexByName(fields);
        List<IndexDef> indexes = new ArrayList<>();
        Set<String> codes = new HashSet<>();
        JsonNode indexesNode = root.get("indexes");
        if (indexesNode != null && !indexesNode.isNull()) {
            if (!indexesNode.isArray()) {
                throw new ServiceException(AppDataErrors.VALIDATION_ERROR);
            }
            // 与方案限制一致，单表标量索引不超过 5 个。
            if (indexesNode.size() > MAX_INDEXES) {
                throw new ServiceException(AppDataErrors.LIMIT_EXCEEDED);
            }
            for (JsonNode node : indexesNode) {
                IndexDef index = parseIndex(node, fieldMap);
                if (!codes.add(index.code())) {
                    throw new ServiceException(new com.miledock.framework.common.exception.ErrorCode(
                            AppDataErrors.VALIDATION_ERROR.code(), "索引编码重复：" + index.code()));
                }
                indexes.add(index);
            }
        }
        return new TableSchema(tableCode, name, fields, indexes);
    }

    /** 转换为入库的 schema_json 结构，只保留规范字段。 */
    public ObjectNode toJson() {
        ObjectNode root = NODES.objectNode();
        root.put("tableCode", tableCode);
        root.put("name", name);
        ArrayNode fieldArray = root.putArray("fields");
        for (FieldDef field : fields) {
            ObjectNode node = fieldArray.addObject();
            node.put("name", field.name());
            node.put("type", field.type().name());
            node.put("required", field.required());
            if (field.label() != null) {
                node.put("label", field.label());
            }
            if (field.hasDefault()) {
                node.set("defaultValue", field.defaultValue());
            }
            if (field.min() != null) {
                node.put("min", field.min());
            }
            if (field.max() != null) {
                node.put("max", field.max());
            }
            if (field.minLength() != null) {
                node.put("minLength", field.minLength());
            }
            if (field.maxLength() != null) {
                node.put("maxLength", field.maxLength());
            }
            if (field.enumValues() != null) {
                ArrayNode values = node.putArray("enumValues");
                for (String value : field.enumValues()) {
                    values.add(value);
                }
            }
        }
        ArrayNode indexArray = root.putArray("indexes");
        for (IndexDef index : indexes) {
            ObjectNode node = indexArray.addObject();
            node.put("code", index.code());
            node.put("field", index.field());
            node.put("type", index.type().name());
        }
        return root;
    }

    /** 将索引定义序列化为 index_defs 字段。 */
    public ArrayNode indexDefsJson() {
        ArrayNode array = NODES.arrayNode();
        for (IndexDef index : indexes) {
            ObjectNode node = array.addObject();
            node.put("code", index.code());
            node.put("field", index.field());
            node.put("type", index.type().name());
        }
        return array;
    }

    public String tableCode() {
        return tableCode;
    }

    public String name() {
        return name;
    }

    public List<FieldDef> fields() {
        return fields;
    }

    public List<IndexDef> indexes() {
        return indexes;
    }

    public FieldDef field(String name) {
        return fieldByName.get(name);
    }

    public IndexDef index(String code) {
        return indexByCode.get(code);
    }

    /** 校验业务数据并返回规范化后的内部值，含必填与默认值处理。 */
    public Map<String, Object> validateRecord(JsonNode row, String prefix) {
        if (row == null || !row.isObject()) {
            throw DataValidationException.field(prefix, "必须是 JSON 对象");
        }
        for (String key : row.propertyNames()) {
            if (!fieldByName.containsKey(key)) {
                throw DataValidationException.field(prefix + "." + key, "不是已定义的字段");
            }
        }
        Map<String, Object> values = new LinkedHashMap<>();
        for (FieldDef field : fields) {
            String path = prefix == null ? field.name() : prefix + "." + field.name();
            JsonNode raw = row.get(field.name());
            if (FieldDef.isBlank(raw)) {
                if (field.hasDefault()) {
                    values.put(field.name(), field.defaultAsValue());
                    continue;
                }
                if (field.required()) {
                    throw DataValidationException.field(path, "不能为空");
                }
                continue;
            }
            values.put(field.name(), field.toValue(raw, path));
        }
        return values;
    }

    /** 将内部值序列化为业务 JSON。 */
    public ObjectNode toRecordJson(Map<String, Object> values) {
        ObjectNode node = NODES.objectNode();
        for (Map.Entry<String, Object> entry : values.entrySet()) {
            FieldDef field = fieldByName.get(entry.getKey());
            // 业务数据只记录已定义字段，未知字段已在验证阶段拒绝。
            if (field != null) {
                node.set(entry.getKey(), field.toJson(entry.getValue()));
            }
        }
        return node;
    }

    private static FieldDef parseField(JsonNode node) {
        if (node == null || !node.isObject()) {
            throw new ServiceException(AppDataErrors.VALIDATION_ERROR);
        }
        String name = requireText(node, "name");
        if (!FIELD_NAME.matcher(name).matches()) {
            throw new ServiceException(new com.miledock.framework.common.exception.ErrorCode(
                    AppDataErrors.VALIDATION_ERROR.code(), "字段名格式不合法：" + name));
        }
        if (RESERVED_FIELDS.contains(name)) {
            throw new ServiceException(new com.miledock.framework.common.exception.ErrorCode(
                    AppDataErrors.VALIDATION_ERROR.code(), "字段名与平台保留字段冲突：" + name));
        }
        String typeText = requireText(node, "type");
        DataFieldType type;
        try {
            type = DataFieldType.valueOf(typeText);
        } catch (IllegalArgumentException ex) {
            throw new ServiceException(new com.miledock.framework.common.exception.ErrorCode(
                    AppDataErrors.VALIDATION_ERROR.code(), "不支持的字段类型：" + typeText));
        }
        boolean required = node.path("required").booleanValue(false);
        String label = textOrNull(node, "label");
        if (label != null && label.codePointCount(0, label.length()) > 80) {
            throw new ServiceException(AppDataErrors.VALIDATION_ERROR);
        }
        BigDecimal min = decimalOrNull(node, "min");
        BigDecimal max = decimalOrNull(node, "max");
        Integer minLength = integerOrNull(node, "minLength");
        Integer maxLength = integerOrNull(node, "maxLength");
        if (type != DataFieldType.STRING && (minLength != null || maxLength != null)) {
            throw new ServiceException(new com.miledock.framework.common.exception.ErrorCode(
                    AppDataErrors.VALIDATION_ERROR.code(), "只有字符串字段支持长度约束：" + name));
        }
        if (type == DataFieldType.BOOLEAN && (min != null || max != null)) {
            throw new ServiceException(new com.miledock.framework.common.exception.ErrorCode(
                    AppDataErrors.VALIDATION_ERROR.code(), "布尔字段不支持范围约束：" + name));
        }
        if (type == DataFieldType.DATETIME && (min != null || max != null)) {
            throw new ServiceException(new com.miledock.framework.common.exception.ErrorCode(
                    AppDataErrors.VALIDATION_ERROR.code(), "时间字段不支持数值范围约束：" + name));
        }
        if (min != null && max != null && min.compareTo(max) > 0) {
            throw new ServiceException(new com.miledock.framework.common.exception.ErrorCode(
                    AppDataErrors.VALIDATION_ERROR.code(), "最小值不能大于最大值：" + name));
        }
        if (minLength != null && minLength < 0 || maxLength != null && maxLength < 1
                || maxLength != null && maxLength > MAX_STRING_LENGTH) {
            throw new ServiceException(new com.miledock.framework.common.exception.ErrorCode(
                    AppDataErrors.VALIDATION_ERROR.code(), "字符串长度约束不合法：" + name));
        }
        if (minLength != null && maxLength != null && minLength > maxLength) {
            throw new ServiceException(new com.miledock.framework.common.exception.ErrorCode(
                    AppDataErrors.VALIDATION_ERROR.code(), "最小长度不能大于最大长度：" + name));
        }
        List<String> enumValues = null;
        JsonNode enumNode = node.get("enumValues");
        if (enumNode != null && !enumNode.isNull()) {
            if (type != DataFieldType.STRING || !enumNode.isArray() || enumNode.isEmpty()) {
                throw new ServiceException(AppDataErrors.VALIDATION_ERROR);
            }
            enumValues = new ArrayList<>();
            for (JsonNode item : enumNode) {
                if (!item.isString() || item.stringValue().isEmpty() || enumValues.contains(item.stringValue())
                        || item.stringValue().codePointCount(0, item.stringValue().length()) > 200) {
                    throw new ServiceException(AppDataErrors.VALIDATION_ERROR);
                }
                enumValues.add(item.stringValue());
            }
            enumValues = List.copyOf(enumValues);
        }
        boolean hasDefault = node.has("defaultValue") && !node.get("defaultValue").isNull();
        JsonNode defaultValue = hasDefault ? node.get("defaultValue") : null;
        FieldDef field = new FieldDef(name, type, required, label, hasDefault, defaultValue,
                min, max, minLength, maxLength, enumValues);
        if (hasDefault) {
            try {
                // 导入阶段即校验默认值，保证入库 Schema 与默认值一致。
                field.defaultAsValue();
            } catch (DataValidationException ex) {
                throw new ServiceException(new com.miledock.framework.common.exception.ErrorCode(
                        AppDataErrors.VALIDATION_ERROR.code(), "默认值不符合字段约束：" + name));
            }
        }
        return field;
    }

    private static IndexDef parseIndex(JsonNode node, Map<String, FieldDef> fields) {
        if (node == null || !node.isObject()) {
            throw new ServiceException(AppDataErrors.VALIDATION_ERROR);
        }
        String code = requireText(node, "code");
        if (!INDEX_CODE.matcher(code).matches()) {
            throw new ServiceException(AppDataErrors.VALIDATION_ERROR);
        }
        String fieldName = requireText(node, "field");
        FieldDef field = fields.get(fieldName);
        if (field == null) {
            throw new ServiceException(new com.miledock.framework.common.exception.ErrorCode(
                    AppDataErrors.VALIDATION_ERROR.code(), "索引字段不存在：" + fieldName));
        }
        String typeText = requireText(node, "type");
        IndexValueType type;
        try {
            type = IndexValueType.valueOf(typeText);
        } catch (IllegalArgumentException ex) {
            throw new ServiceException(AppDataErrors.VALIDATION_ERROR);
        }
        if (field.type().indexType() != type) {
            throw new ServiceException(new com.miledock.framework.common.exception.ErrorCode(
                    AppDataErrors.VALIDATION_ERROR.code(), "索引类型与字段类型不一致：" + code));
        }
        return new IndexDef(code, fieldName, type);
    }

    private static String requireText(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || !value.isString() || value.stringValue().isBlank()) {
            throw new ServiceException(new com.miledock.framework.common.exception.ErrorCode(
                    AppDataErrors.VALIDATION_ERROR.code(), "缺少必要字段：" + field));
        }
        return value.stringValue().strip();
    }

    private static String textOrNull(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        if (!value.isString()) {
            throw new ServiceException(AppDataErrors.VALIDATION_ERROR);
        }
        String text = value.stringValue().strip();
        return text.isEmpty() ? null : text;
    }

    private static BigDecimal decimalOrNull(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        if (!value.isNumber()) {
            throw new ServiceException(AppDataErrors.VALIDATION_ERROR);
        }
        return value.decimalValue();
    }

    private static Integer integerOrNull(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        if (!value.isNumber()) {
            throw new ServiceException(AppDataErrors.VALIDATION_ERROR);
        }
        BigDecimal decimal = value.decimalValue();
        if (decimal.stripTrailingZeros().scale() > 0) {
            throw new ServiceException(AppDataErrors.VALIDATION_ERROR);
        }
        try {
            return decimal.toBigIntegerExact().intValueExact();
        } catch (ArithmeticException ex) {
            throw new ServiceException(AppDataErrors.VALIDATION_ERROR);
        }
    }
}
