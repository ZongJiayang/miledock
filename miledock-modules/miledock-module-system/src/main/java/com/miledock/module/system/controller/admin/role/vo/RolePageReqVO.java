package com.miledock.module.system.controller.admin.role.vo;

import com.miledock.framework.common.enums.CommonStatusEnum;
import com.miledock.framework.common.page.PageParam;

import io.swagger.v3.oas.annotations.media.Schema;

import lombok.Getter;
import lombok.Setter;

/** 角色分页条件。 */
@Getter
@Setter
public class RolePageReqVO extends PageParam {
    @Schema(description = "角色名")
    private String name;

    @Schema(description = "编码")
    private String code;

    @Schema(description = "状态")
    private CommonStatusEnum status;
}
