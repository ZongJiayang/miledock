package com.miledock.module.user.api.user.dto;

import com.miledock.framework.common.enums.CommonStatusEnum;

import io.swagger.v3.oas.annotations.media.Schema;

/** 公开用户信息。 */
@Schema(description = "公开用户信息")
public record UserRespDTO(
        @Schema(description = "用户编号") Long id,
        @Schema(description = "业务标识") String code,
        @Schema(description = "用户名") String username,
        @Schema(description = "昵称") String nickname,
        @Schema(description = "头像") String avatar,
        @Schema(description = "用户状态") CommonStatusEnum status) {}
