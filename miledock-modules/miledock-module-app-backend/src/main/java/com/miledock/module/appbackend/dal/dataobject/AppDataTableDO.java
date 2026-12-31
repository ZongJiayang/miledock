package com.miledock.module.appbackend.dal.dataobject;

import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

/** 虚拟表定义读写对象，Schema 与索引定义在入库时保留原始 JSON 文本。 */
@Getter
@Setter
public class AppDataTableDO {
    /** 主键。 */
    private Long id;
    /** 所属应用主键。 */
    private Long appId;
    /** 应用内表标识。 */
    private String tableCode;
    /** 展示名称。 */
    private String name;
    /** 字段定义、约束和默认值 JSON 文本。 */
    private String schemaJson;
    /** 标量索引定义 JSON 文本。 */
    private String indexDefs;
    /** 当前 Schema 版本。 */
    private Integer schemaVersion;
    /** 状态：1 启用，0 禁用。 */
    private Integer status;
    /** 创建时间。 */
    private OffsetDateTime createTime;
    /** 更新时间。 */
    private OffsetDateTime updateTime;
}
