package com.miledock.module.system.controller.admin.permission.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;

/** 覆盖角色菜单。 */
@Schema(description = "覆盖角色菜单")
public record RoleMenuReqVO(
        @Schema(description = "角色编号") @NotNull @Positive Long roleId,
        @Schema(description = "菜单编号集合（空列表清空）") @NotNull @Size(max = 2000)
                List<@NotNull @Positive Long> menuIds) {}
