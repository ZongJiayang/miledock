package com.miledock.module.appbackend.controller.client.data.vo;

import tools.jackson.databind.JsonNode;

import java.time.OffsetDateTime;
import java.util.List;

/** 管理端数据预览结果，默认只读展示记录 ID、业务字段与审计时间。 */
public record AppDataRecordPreviewRespVO(List<RecordItem> list, long total, int page, int pageSize) {
    /** 单条记录预览项。 */
    public record RecordItem(String id, JsonNode data, OffsetDateTime createTime, OffsetDateTime updateTime) {}
}
