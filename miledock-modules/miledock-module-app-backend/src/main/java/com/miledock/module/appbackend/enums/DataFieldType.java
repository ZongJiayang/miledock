package com.miledock.module.appbackend.enums;

/** 虚拟表字段类型，一期只支持标量。 */
public enum DataFieldType {
    STRING, INTEGER, NUMBER, BOOLEAN, DATETIME;

    /** 对应的类型化索引值类型。 */
    public IndexValueType indexType() {
        return switch (this) {
            case STRING -> IndexValueType.TEXT;
            case INTEGER, NUMBER -> IndexValueType.NUMBER;
            case BOOLEAN -> IndexValueType.BOOLEAN;
            case DATETIME -> IndexValueType.DATETIME;
        };
    }

    /** 数值字段可用于聚合计算。 */
    public boolean numeric() {
        return this == INTEGER || this == NUMBER;
    }
}
