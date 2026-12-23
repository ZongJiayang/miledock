package com.miledock.module.system.controller.admin.role.vo;

import com.miledock.framework.common.enums.CommonStatusEnum;
import com.miledock.module.system.enums.RoleType;

import io.swagger.v3.oas.annotations.media.Schema;

/** 角色详情。 */
@Schema(description = "角色详情")
public record RoleRespVO(
        @Schema(description = "主键") Long id,
        @Schema(description = "角色名") String name,
        @Schema(description = "角色编码") String code,
        @Schema(description = "排序") Integer sort,
        @Schema(description = "状态") CommonStatusEnum status,
        @Schema(description = "内置或自定义") RoleType type,
        @Schema(description = "备注") String remark) {}
