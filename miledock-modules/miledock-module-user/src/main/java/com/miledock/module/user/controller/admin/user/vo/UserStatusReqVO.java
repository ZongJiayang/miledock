package com.miledock.module.user.controller.admin.user.vo;

import com.miledock.framework.common.enums.CommonStatusEnum;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** 调整用户状态。 */
@Schema(description = "调整用户状态")
public record UserStatusReqVO(
        @Schema(description = "用户编号") @NotNull @Positive Long id,
        @Schema(description = "状态") @NotNull CommonStatusEnum status) {}
