package com.miledock.module.appbackend.controller.client.data.vo;

import tools.jackson.databind.JsonNode;

import java.time.OffsetDateTime;

/** 使用 TEST 环境执行接口草稿的结果，同时展示命中执行计划与耗时。 */
public record AppDataEndpointTestRespVO(
        boolean success,
        JsonNode result,
        String error,
        long elapsedMs) {}
