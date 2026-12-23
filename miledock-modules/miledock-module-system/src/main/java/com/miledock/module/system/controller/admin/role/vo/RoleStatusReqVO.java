package com.miledock.module.system.controller.admin.role.vo;

import com.miledock.framework.common.enums.CommonStatusEnum;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** 变更角色状态。 */
@Schema(description = "变更角色状态")
public record RoleStatusReqVO(
        @Schema(description = "编号") @NotNull @Positive Long id,
        @Schema(description = "状态") @NotNull CommonStatusEnum status) {}
