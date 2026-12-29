package com.miledock.module.system.controller.admin.role.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** 新增角色请求。 */
@Getter
@Setter
public class RoleCreateReqVO {
    @Schema(description = "角色编码，未删除范围内唯一")
    @NotBlank @Size(max = 64)
    private String code;
    @Schema(description = "角色名称")
    @NotBlank @Size(max = 100)
    private String name;
    @Schema(description = "备注")
    @Size(max = 500)
    private String remark;
}
