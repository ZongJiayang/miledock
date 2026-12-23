package com.miledock.module.system.controller.admin.permission.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;

/** 覆盖用户角色。 */
@Schema(description = "覆盖用户角色")
public record UserRoleReqVO(
        @Schema(description = "用户编号") @NotNull @Positive Long userId,
        @Schema(description = "角色编号集合（空列表清空）") @NotNull @Size(max = 500)
                List<@NotNull @Positive Long> roleIds) {}
