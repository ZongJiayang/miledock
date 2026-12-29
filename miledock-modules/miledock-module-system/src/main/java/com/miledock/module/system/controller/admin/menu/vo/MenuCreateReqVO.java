package com.miledock.module.system.controller.admin.menu.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** 新增菜单请求。 */
@Getter
@Setter
public class MenuCreateReqVO {
    @Schema(description = "父菜单ID，根节点传0或不传")
    @PositiveOrZero
    private Long parentId;
    @Schema(description = "菜单编码，未删除范围内唯一")
    @NotBlank
    @Size(max = 64)
    private String code;
    @Schema(description = "菜单名称")
    @NotBlank
    @Size(max = 100)
    private String name;
    @Schema(description = "前端路由地址，可含查询串；目录可为空")
    @Size(max = 255)
    private String path;
    @Schema(description = "前端图标名")
    @Size(max = 64)
    private String icon;
    @Schema(description = "所需权限编码，为空表示登录可见")
    @Size(max = 128)
    private String permissionCode;
    @Schema(description = "展示位置：TOP顶部导航、ACCOUNT账号菜单、APPCENTER应用中心侧栏")
    @NotBlank
    private String placement;
    @Schema(description = "分组名称，应用中心侧栏分组用")
    @Size(max = 64)
    private String groupName;
    @Schema(description = "是否需要账密账号登录")
    private Boolean requiresAccount;
    @Schema(description = "是否在用户端展示")
    private Boolean visible;
    @Schema(description = "同级排序")
    @Min(0)
    private Integer sort;
    @Schema(description = "备注")
    @Size(max = 500)
    private String remark;
}
