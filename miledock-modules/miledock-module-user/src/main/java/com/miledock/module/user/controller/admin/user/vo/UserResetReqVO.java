package com.miledock.module.user.controller.admin.user.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** 重置密码。 */
@Schema(description = "重置密码")
public record UserResetReqVO(
        @Schema(description = "用户编号") @NotNull @Positive Long id,
        @Schema(description = "新密码") @NotBlank @Size(min = 10, max = 128) String password) {}
