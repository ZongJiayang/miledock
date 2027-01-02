package com.miledock.module.system.api.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** 跨模块展示账号归属时使用的平台用户简要信息。 */
public record UserBriefDTO(
        @Schema(description = "平台用户主键") Long id,
        @Schema(description = "用户编码") String code,
        @Schema(description = "用户名称") String name) {}
