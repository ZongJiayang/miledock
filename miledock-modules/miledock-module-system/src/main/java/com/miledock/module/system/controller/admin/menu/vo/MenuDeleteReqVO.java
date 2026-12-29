package com.miledock.module.system.controller.admin.menu.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;

/** 删除菜单请求。存在子菜单时须先移除子节点。 */
@Getter
@Setter
public class MenuDeleteReqVO {
    @Schema(description = "菜单主键")
    @NotNull
    @Positive
    private Long id;
}
