package com.miledock.module.appbackend.dal.dataobject;

import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

/** 数据行视图，供 Service 解析与调试展示。 */
@Getter
@Setter
public class DataRecordRow {
    /** 记录主键。 */
    private Long id;
    /** 业务数据 JSON 文本。 */
    private String data;
    /** 创建人。 */
    private Long creator;
    /** 创建时间。 */
    private OffsetDateTime createTime;
    /** 修改人。 */
    private Long updater;
    /** 修改时间。 */
    private OffsetDateTime updateTime;
}
