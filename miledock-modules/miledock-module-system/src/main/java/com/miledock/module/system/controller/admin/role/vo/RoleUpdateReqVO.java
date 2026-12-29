package com.miledock.module.system.controller.admin.role.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** 编辑角色请求。内置角色编码禁止变更。 */
@Getter
@Setter
public class RoleUpdateReqVO {
    @Schema(description = "角色主键")
    @NotNull @Positive
    private Long id;
    @Schema(description = "角色编码")
    @NotBlank @Size(max = 64)
    private String code;
    @Schema(description = "角色名称")
    @NotBlank @Size(max = 100)
    private String name;
    @Schema(description = "备注，传空可清除")
    @Size(max = 500)
    private String remark;
}
