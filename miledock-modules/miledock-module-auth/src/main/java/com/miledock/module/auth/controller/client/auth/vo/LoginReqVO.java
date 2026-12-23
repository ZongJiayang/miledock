package com.miledock.module.auth.controller.client.auth.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 用户名登录。 */
@Schema(description = "用户名登录")
public record LoginReqVO(
        @Schema(description = "用户名") @NotBlank @Size(max = 128) String username,
        @Schema(description = "密码") @NotBlank @Size(max = 128) String password) {}
