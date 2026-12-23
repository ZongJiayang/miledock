package com.miledock.module.system.controller.admin.menu.vo;

import com.miledock.framework.common.enums.CommonStatusEnum;
import com.miledock.framework.satoken.config.PermissionCode;
import com.miledock.module.system.enums.MenuType;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/** 保存菜单。 */
@Schema(description = "保存菜单")
public record MenuSaveReqVO(
        @Schema(description = "编号（更新必填）") @Positive Long id,
        @Schema(description = "父节点（零为根）") @NotNull @PositiveOrZero Long parentId,
        @Schema(description = "名称") @NotBlank @Size(max = 64) String name,
        @Schema(description = "目录菜单或按钮") @NotNull MenuType type,
        @Schema(description = "权限标识") @Pattern(regexp = PermissionCode.FORMAT) @Size(max = 128)
                String permission,
        @Schema(description = "路由") @Size(max = 256) String path,
        @Schema(description = "组件") @Size(max = 256) String component,
        @Schema(description = "组件名") @Size(max = 128) String componentName,
        @Schema(description = "图标") @Size(max = 128) String icon,
        @Schema(description = "排序") @NotNull Integer sort,
        @Schema(description = "可见") @NotNull Boolean visible,
        @Schema(description = "缓存页面") @NotNull Boolean keepAlive,
        @Schema(description = "状态") @NotNull CommonStatusEnum status,
        @Schema(description = "备注") @Size(max = 500) String remark) {}
