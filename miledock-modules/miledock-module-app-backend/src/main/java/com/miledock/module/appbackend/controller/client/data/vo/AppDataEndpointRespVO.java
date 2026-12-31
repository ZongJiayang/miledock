package com.miledock.module.appbackend.controller.client.data.vo;

import tools.jackson.databind.JsonNode;

import java.time.OffsetDateTime;

/** 接口配置详情：草稿、当前发布版本与发布状态。 */
public record AppDataEndpointRespVO(
        String endpointCode,
        String name,
        String tableCode,
        String op,
        JsonNode draftConfig,
        Integer publishedVersion,
        String status,
        OffsetDateTime updateTime) {}
