package com.miledock.module.appbackend.controller.client.data.vo;

import tools.jackson.databind.JsonNode;

import java.time.OffsetDateTime;

/** 接口发布历史项。 */
public record AppDataEndpointVersionRespVO(
        int version,
        int schemaVersion,
        JsonNode config,
        Long publishBy,
        OffsetDateTime publishTime) {}
