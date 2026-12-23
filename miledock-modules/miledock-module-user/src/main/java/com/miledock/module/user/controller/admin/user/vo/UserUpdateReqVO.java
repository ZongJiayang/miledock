package com.miledock.module.user.controller.admin.user.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** 编辑用户。 */
@Schema(description = "编辑用户")
public record UserUpdateReqVO(
        @Schema(description = "用户编号") @NotNull @Positive Long id,
        @Schema(description = "昵称") @NotBlank @Size(max = 64) String nickname,
        @Schema(description = "头像") @Size(max = 512) String avatar,
        @Schema(description = "备注") @Size(max = 500) String remark) {}
