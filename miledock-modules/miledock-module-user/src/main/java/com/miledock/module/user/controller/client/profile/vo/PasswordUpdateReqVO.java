package com.miledock.module.user.controller.client.profile.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 修改本人密码。 */
@Schema(description = "修改本人密码")
public record PasswordUpdateReqVO(
        @Schema(description = "原密码") @NotBlank @Size(max = 128) String oldPassword,
        @Schema(description = "新密码") @NotBlank @Size(min = 10, max = 128) String newPassword) {}
