package com.miledock.module.auth.controller.client.auth.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 注册普通用户。 */
@Schema(description = "注册普通用户")
public record RegisterReqVO(
        @Schema(description = "用户名（3至64位）") @NotBlank @Pattern(regexp = "[a-zA-Z0-9_.-]{3,64}")
                String username,
        @Schema(description = "密码（10至128位）") @NotBlank @Size(min = 10, max = 128) String password,
        @Schema(description = "昵称") @NotBlank @Size(max = 64) String nickname) {}
