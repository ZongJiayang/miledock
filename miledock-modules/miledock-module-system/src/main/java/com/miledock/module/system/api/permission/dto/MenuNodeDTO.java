package com.miledock.module.system.api.permission.dto;

import com.miledock.framework.common.enums.CommonStatusEnum;
import com.miledock.module.system.enums.MenuType;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** 菜单树节点。 */
@Schema(description = "菜单树节点")
public record MenuNodeDTO(
        @Schema(description = "主键") Long id,
        @Schema(description = "父节点（零为根）") Long parentId,
        @Schema(description = "名称") String name,
        @Schema(description = "目录菜单或按钮") MenuType type,
        @Schema(description = "权限标识") String permission,
        @Schema(description = "路由") String path,
        @Schema(description = "组件") String component,
        @Schema(description = "组件名") String componentName,
        @Schema(description = "图标") String icon,
        @Schema(description = "排序") Integer sort,
        @Schema(description = "可见") Boolean visible,
        @Schema(description = "缓存页面") Boolean keepAlive,
        @Schema(description = "状态") CommonStatusEnum status,
        @Schema(description = "备注") String remark,
        @Schema(description = "子菜单") List<MenuNodeDTO> children) {}
