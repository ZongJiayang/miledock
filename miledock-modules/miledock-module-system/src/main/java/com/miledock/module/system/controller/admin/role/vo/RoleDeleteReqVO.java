package com.miledock.module.system.controller.admin.role.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;

/** 删除角色请求。逻辑删除前须移除全部绑定。 */
@Getter
@Setter
public class RoleDeleteReqVO {
    @Schema(description = "角色主键")
    @NotNull @Positive
    private Long id;
}
