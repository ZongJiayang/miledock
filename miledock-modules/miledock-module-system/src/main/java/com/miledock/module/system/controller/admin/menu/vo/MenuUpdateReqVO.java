package com.miledock.module.system.controller.admin.menu.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** 编辑菜单请求。 */
@Getter
@Setter
public class MenuUpdateReqVO {
    @Schema(description = "菜单主键")
    @NotNull
    @Positive
    private Long id;
    @Schema(description = "父菜单ID，根节点传0")
    @NotNull
    @PositiveOrZero
    private Long parentId;
    @Schema(description = "菜单编码")
    @NotBlank
    @Size(max = 64)
    private String code;
    @Schema(description = "菜单名称")
    @NotBlank
    @Size(max = 100)
    private String name;
    @Schema(description = "前端路由地址，传空为目录")
    @Size(max = 255)
    private String path;
    @Schema(description = "前端图标名，传空可清除")
    @Size(max = 64)
    private String icon;
    @Schema(description = "所需权限编码，传空表示登录可见")
    @Size(max = 128)
    private String permissionCode;
    @Schema(description = "展示位置：TOP、ACCOUNT、APPCENTER")
    @NotBlank
    private String placement;
    @Schema(description = "分组名称，传空可清除")
    @Size(max = 64)
    private String groupName;
    @Schema(description = "是否需要账密账号登录")
    @NotNull
    private Boolean requiresAccount;
    @Schema(description = "是否在用户端展示")
    @NotNull
    private Boolean visible;
    @Schema(description = "同级排序")
    @NotNull
    @Min(0)
    private Integer sort;
    @Schema(description = "备注，传空可清除")
    @Size(max = 500)
    private String remark;
}
