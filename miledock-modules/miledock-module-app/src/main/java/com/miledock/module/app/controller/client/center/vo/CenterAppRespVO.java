package com.miledock.module.app.controller.client.center.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

/** 应用中心列表、创建、资料更新、启停与发布接口返回的应用卡片。 */
public record CenterAppRespVO(
        @Schema(description = "用于关联网页和后端服务的应用中心编码") String appCode,
        @Schema(description = "应用名称") String name,
        @Schema(description = "应用描述，未填写时为空") String description,
        @Schema(description = "应用状态，ENABLED 为启用，DISABLED 为停用") String status,
        @Schema(description = "是否已发布") Boolean published,
        @Schema(description = "最近一次发布时间，未发布时为空") OffsetDateTime publishedAt,
        @Schema(description = "图标 JSON 文本，旧应用未设置时为空") String appearanceJson,
        @Schema(description = "应用创建时间") OffsetDateTime createdAt,
        @Schema(description = "应用最近更新时间") OffsetDateTime updatedAt) {}
