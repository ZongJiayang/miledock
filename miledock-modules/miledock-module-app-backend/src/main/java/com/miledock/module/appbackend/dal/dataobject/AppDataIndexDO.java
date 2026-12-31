package com.miledock.module.appbackend.dal.dataobject;

import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

/** 类型化索引行，只读写业务字段，审计字段由 SQL 负责。 */
@Getter
@Setter
public class AppDataIndexDO {
    /** 主键。 */
    private Long id;
    /** 虚拟表主键。 */
    private Long tableId;
    /** 数据记录主键。 */
    private Long recordId;
    /** 环境：TEST / PROD。 */
    private String env;
    /** 索引编码。 */
    private String indexCode;
    /** 索引值类型。 */
    private String valueType;
    /** 文本值。 */
    private String textVal;
    /** 数值。 */
    private java.math.BigDecimal numVal;
    /** 布尔值。 */
    private Boolean boolVal;
    /** 时间值。 */
    private OffsetDateTime timeVal;
}
