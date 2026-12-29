package com.miledock.module.system.controller.admin.user.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;

/** 删除系统用户请求。逻辑删除并清理角色绑定。 */
@Getter
@Setter
public class UserDeleteReqVO {
    @Schema(description = "用户主键")
    @NotNull @Positive
    private Long id;
}
