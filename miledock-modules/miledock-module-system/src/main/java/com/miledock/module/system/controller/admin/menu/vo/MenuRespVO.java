package com.miledock.module.system.controller.admin.menu.vo;

import com.miledock.framework.common.enums.CommonStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

/** 菜单详情。树形接口返回时 children 为已挂载的子菜单，详情接口 children 为空。 */
@Getter
@Setter
@AllArgsConstructor
public class MenuRespVO {
    @Schema(description = "主键")
    private final Long id;
    @Schema(description = "父菜单ID，根为0")
    private final Long parentId;
    @Schema(description = "菜单编码")
    private final String code;
    @Schema(description = "菜单名称")
    private final String name;
    @Schema(description = "前端路由地址")
    private final String path;
    @Schema(description = "前端图标名")
    private final String icon;
    @Schema(description = "所需权限编码")
    private final String permissionCode;
    @Schema(description = "展示位置：TOP、ACCOUNT、APPCENTER")
    private final String placement;
    @Schema(description = "分组名称")
    private final String groupName;
    @Schema(description = "是否需要账密账号登录")
    private final Boolean requiresAccount;
    @Schema(description = "是否在用户端展示")
    private final Boolean visible;
    @Schema(description = "排序")
    private final Integer sort;
    @Schema(description = "状态")
    private final CommonStatusEnum status;
    @Schema(description = "备注")
    private final String remark;
    @Schema(description = "创建时间")
    private final OffsetDateTime createTime;
    @Schema(description = "更新时间")
    private final OffsetDateTime updateTime;
    @Schema(description = "子菜单")
    private List<MenuRespVO> children = new ArrayList<>();
}
