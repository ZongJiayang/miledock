package com.miledock.module.appbackend.service.data.model;

import com.miledock.module.appbackend.enums.DataFieldType;
import com.miledock.module.appbackend.enums.IndexValueType;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.JsonNodeFactory;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 已校验的字段定义，集中字段类型判断、值校验与业务 JSON 序列化。 */
public record FieldDef(
        String name,
        DataFieldType type,
        boolean required,
        String label,
        boolean hasDefault,
        JsonNode defaultValue,
        BigDecimal min,
        BigDecimal max,
        Integer minLength,
        Integer maxLength,
        List<String> enumValues) {

    private static final JsonNodeFactory NODES = JsonNodeFactory.instance;

    /** 业务值是否为空（缺失、null 或空字符串）。 */
    public static boolean isBlank(JsonNode value) {
        return value == null || value.isNull() || (value.isString() && value.stringValue().isEmpty());
    }

    /** 校验外部传入业务值并转换为规范化的内部表示。 */
    public Object toValue(JsonNode value, String path) {
        return switch (type) {
            case STRING -> toText(value, path);
            case INTEGER -> toInteger(value, path);
            case NUMBER -> toNumber(value, path);
            case BOOLEAN -> toBoolean(value, path);
            case DATETIME -> toDatetime(value, path);
        };
    }

    /** 将内部值转换为写入 app_data_record.data 的 JSON 节点。 */
    public JsonNode toJson(Object value) {
        if (value == null) {
            return NODES.nullNode();
        }
        if (value instanceof String text) {
            return NODES.stringNode(text);
        }
        if (value instanceof Boolean bool) {
            return NODES.booleanNode(bool);
        }
        if (value instanceof Long number) {
            return NODES.numberNode(number);
        }
        if (value instanceof BigDecimal decimal) {
            return NODES.numberNode(decimal);
        }
        if (value instanceof OffsetDateTime time) {
            return NODES.stringNode(DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(time));
        }
        return NODES.stringNode(value.toString());
    }

    /** 校验默认值并返回其内部表示，未配置默认值时返回 null。 */
    public Object defaultAsValue() {
        return hasDefault ? toValue(defaultValue, name) : null;
    }

    /** 返回不可变字段映射，按字段名索引。 */
    public static Map<String, FieldDef> indexByName(List<FieldDef> fields) {
        Map<String, FieldDef> map = new LinkedHashMap<>();
        for (FieldDef field : fields) {
            map.put(field.name(), field);
        }
        return Map.copyOf(map);
    }

    private String toText(JsonNode value, String path) {
        if (!value.isString()) {
            throw DataValidationException.field(path, "必须是字符串");
        }
        String text = value.stringValue();
        if (enumValues != null && !enumValues.contains(text)) {
            throw DataValidationException.field(path, "不在允许的枚举值中");
        }
        int length = text.codePointCount(0, text.length());
        if (minLength != null && length < minLength) {
            throw DataValidationException.field(path, "长度不能小于 " + minLength);
        }
        if (maxLength != null && length > maxLength) {
            throw DataValidationException.field(path, "长度不能超过 " + maxLength);
        }
        return text;
    }

    private BigDecimal toNumber(JsonNode value, String path) {
        BigDecimal number = readDecimal(value, path);
        checkRange(number, path);
        return number;
    }

    private Long toInteger(JsonNode value, String path) {
        BigDecimal number = readDecimal(value, path);
        checkRange(number, path);
        if (number.stripTrailingZeros().scale() > 0) {
            throw DataValidationException.field(path, "必须是整数");
        }
        try {
            return number.toBigIntegerExact().longValueExact();
        } catch (ArithmeticException ex) {
            throw DataValidationException.field(path, "整数超出支持范围");
        }
    }

    private static BigDecimal readDecimal(JsonNode value, String path) {
        BigDecimal number;
        if (value.isNumber()) {
            number = value.decimalValue();
        } else if (value.isString()) {
            try {
                number = new BigDecimal(value.stringValue().strip());
            } catch (NumberFormatException ex) {
                throw DataValidationException.field(path, "必须是数字");
            }
        } else {
            throw DataValidationException.field(path, "必须是数字");
        }
        if (number.precision() - number.scale() > 18 || number.scale() > 6) {
            throw DataValidationException.field(path, "数值超出支持范围");
        }
        return number;
    }

    private void checkRange(BigDecimal number, String path) {
        if (min != null && number.compareTo(min) < 0) {
            throw DataValidationException.field(path, "不能小于 " + min.stripTrailingZeros().toPlainString());
        }
        if (max != null && number.compareTo(max) > 0) {
            throw DataValidationException.field(path, "不能大于 " + max.stripTrailingZeros().toPlainString());
        }
    }

    private Boolean toBoolean(JsonNode value, String path) {
        if (!value.isBoolean()) {
            throw DataValidationException.field(path, "必须是布尔值");
        }
        return value.booleanValue();
    }

    private OffsetDateTime toDatetime(JsonNode value, String path) {
        return parseDatetime(value, path);
    }

    /**
     * 将已校验的记录值转换为索引列值。整数字段保留 Long 的业务表示，写入数值索引时精确转换。
     *
     * @param type 索引定义的值类型
     * @param raw 字段校验得到的内部值
     * @return 对应的索引列值，字段值为空时返回 null
     */
    public static TypedValue indexValue(IndexValueType type, Object raw) {
        if (raw == null) {
            return null;
        }
        return switch (type) {
            case TEXT -> new TypedValue(type, raw.toString(), null, null, null);
            case NUMBER -> {
                BigDecimal number = raw instanceof Long integer ? BigDecimal.valueOf(integer) : (BigDecimal) raw;
                yield new TypedValue(type, null, number, null, null);
            }
            case BOOLEAN -> new TypedValue(type, null, null, (Boolean) raw, null);
            case DATETIME -> new TypedValue(type, null, null, null, (OffsetDateTime) raw);
        };
    }

    /** 将外部查询参数转换为类型化索引列值。 */
    public static TypedValue parseIndexValue(IndexValueType type, JsonNode value, String path) {
        if (value == null || value.isNull()) {
            return null;
        }
        return switch (type) {
            case TEXT -> {
                if (!value.isString()) {
                    throw DataValidationException.field(path, "必须是字符串");
                }
                String text = value.stringValue();
                if (text.codePointCount(0, text.length()) > 256) {
                    throw DataValidationException.field(path, "长度不能超过 256");
                }
                yield new TypedValue(type, text, null, null, null);
            }
            case NUMBER -> {
                BigDecimal number = readDecimal(value, path);
                if (number.precision() - number.scale() > 18) {
                    throw DataValidationException.field(path, "数值超出支持范围");
                }
                yield new TypedValue(type, null, number, null, null);
            }
            case BOOLEAN -> {
                if (!value.isBoolean()) {
                    throw DataValidationException.field(path, "必须是布尔值");
                }
                yield new TypedValue(type, null, null, value.booleanValue(), null);
            }
            case DATETIME -> new TypedValue(type, null, null, null, parseDatetime(value, path));
        };
    }

    private static OffsetDateTime parseDatetime(JsonNode value, String path) {
        if (!value.isString()) {
            throw DataValidationException.field(path, "必须是 ISO-8601 时间字符串");
        }
        String text = value.stringValue().strip();
        try {
            return OffsetDateTime.parse(text, DateTimeFormatter.ISO_OFFSET_DATE_TIME);
        } catch (DateTimeParseException ignored) {
            // 继续尝试不带时区的本地格式。
        }
        try {
            return LocalDateTime.parse(text, DateTimeFormatter.ISO_LOCAL_DATE_TIME).atOffset(ZoneOffset.UTC);
        } catch (DateTimeParseException ignored) {
            // 继续尝试仅日期格式。
        }
        try {
            return LocalDate.parse(text, DateTimeFormatter.ISO_LOCAL_DATE).atStartOfDay().atOffset(ZoneOffset.UTC);
        } catch (DateTimeParseException ex) {
            throw DataValidationException.field(path, "必须是 ISO-8601 时间字符串");
        }
    }

    /** 类型化索引值，只有对应类型的列有值。 */
    public record TypedValue(IndexValueType type, String textVal, BigDecimal numVal, Boolean boolVal,
                             OffsetDateTime timeVal) {}
}
