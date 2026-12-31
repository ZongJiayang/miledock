package com.miledock.module.appbackend.enums;

import java.util.EnumSet;

/** 白名单过滤操作符，按索引类型匹配，动态 SQL 结构由枚举生成。 */
public enum FilterOperator {
    EQ, NE, GT, GTE, LT, LTE;

    /** 判断操作符是否适用于指定索引类型。 */
    public boolean supports(IndexValueType type) {
        return switch (type) {
            case TEXT -> EnumSet.of(EQ, NE).contains(this);
            case BOOLEAN -> EnumSet.of(EQ, NE).contains(this);
            case NUMBER, DATETIME -> true;
        };
    }
}
