package com.miledock.module.appbackend.controller.client.data.vo;

import tools.jackson.databind.JsonNode;

import java.time.OffsetDateTime;
import java.util.List;

/** 虚拟表定义列表项：Schema、索引、版本与 TEST/PROD 数据量。 */
public record AppDataTableRespVO(
        String tableCode,
        String name,
        int schemaVersion,
        int status,
        JsonNode schema,
        List<IndexItem> indexes,
        long testCount,
        long prodCount,
        OffsetDateTime updateTime) {
    /** 标量索引展示项。 */
    public record IndexItem(String code, String field, String type) {}
}
