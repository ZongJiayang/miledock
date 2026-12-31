package com.miledock.module.appbackend.service.data.model;

import com.miledock.module.appbackend.enums.FilterOperator;

/** 服务端生成的受控过滤条件，SQL 结构与操作符只由枚举决定，值全部参数绑定。 */
public record SqlFilter(String indexCode, String typeName, FilterOperator operator,
                        String textVal, java.math.BigDecimal numVal, Boolean boolVal,
                        java.time.OffsetDateTime timeVal) {

    /** 由已校验的索引类型与类型化值构建过滤条件。 */
    public static SqlFilter of(String indexCode, String typeName, FilterOperator operator,
                               FieldDef.TypedValue value) {
        return new SqlFilter(indexCode, typeName, operator,
                value.textVal(), value.numVal(), value.boolVal(), value.timeVal());
    }
}
