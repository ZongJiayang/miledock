package com.miledock.module.system.controller.admin.menu.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

/** 整体替换角色菜单请求，空数组表示清空。 */
@Getter
@Setter
public class RoleMenuAssignReqVO {
    @Schema(description = "角色主键")
    @NotNull
    @Positive
    private Long roleId;
    @Schema(description = "菜单主键集合，整体替换")
    @NotNull
    @Size(max = 200)
    private List<@Positive Long> menuIds;
}
