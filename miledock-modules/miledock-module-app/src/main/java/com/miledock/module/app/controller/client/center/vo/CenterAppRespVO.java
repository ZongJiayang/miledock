package com.miledock.module.app.controller.client.center.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

/** 应用中心列表、创建及资料更新接口返回的应用卡片。 */
public record CenterAppRespVO(
        @Schema(description = "用于关联网页和后端服务的应用中心编码") String appCode,
        @Schema(description = "应用名称") String name,
        @Schema(description = "应用描述，未填写时为空") String description,
        @Schema(description = "应用状态，ENABLED 为启用，DISABLED 为停用") String status,
        @Schema(description = "图标 JSON 文本，旧应用未设置时为空") String appearanceJson,
        @Schema(description = "应用创建时间") OffsetDateTime createdAt,
        @Schema(description = "应用最近更新时间") OffsetDateTime updatedAt) {}
