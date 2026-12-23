package com.miledock.module.user.api.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** 注册账号。 */
@Schema(description = "注册账号")
public record UserCreateReqDTO(
        @Schema(description = "用户名") String username,
        @Schema(description = "密码") String password,
        @Schema(description = "昵称") String nickname) {}
