package com.miledock.module.user.controller.admin.user.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 新增用户。 */
@Schema(description = "新增用户")
public record UserCreateReqVO(
        @Schema(description = "用户名（3至64位）") @NotBlank @Pattern(regexp = "[a-zA-Z0-9_.-]{3,64}")
                String username,
        @Schema(description = "密码（10至128位）") @NotBlank @Size(min = 10, max = 128) String password,
        @Schema(description = "昵称") @NotBlank @Size(max = 64) String nickname,
        @Schema(description = "头像") @Size(max = 512) String avatar,
        @Schema(description = "备注") @Size(max = 500) String remark) {}
