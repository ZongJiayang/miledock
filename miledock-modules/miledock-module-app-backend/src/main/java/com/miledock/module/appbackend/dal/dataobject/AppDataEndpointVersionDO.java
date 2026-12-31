package com.miledock.module.appbackend.dal.dataobject;

import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

/** 接口发布历史快照，只允许新增不允许修改。 */
@Getter
@Setter
public class AppDataEndpointVersionDO {
    /** 主键。 */
    private Long id;
    /** 接口主键。 */
    private Long endpointId;
    /** 发布版本号。 */
    private Integer version;
    /** 发布时绑定的 Schema 版本。 */
    private Integer schemaVersion;
    /** 完整发布配置快照 JSON 文本，结构为 { op, tableId, config }。 */
    private String configJson;
    /** 发布人。 */
    private Long publishBy;
    /** 发布时间。 */
    private OffsetDateTime publishTime;
}
