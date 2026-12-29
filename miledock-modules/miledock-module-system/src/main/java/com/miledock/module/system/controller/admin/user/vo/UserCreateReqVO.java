package com.miledock.module.system.controller.admin.user.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** 新增系统用户请求。统一账号须已存在。 */
@Getter
@Setter
public class UserCreateReqVO {
    @Schema(description = "统一账号ID")
    @NotNull @Positive
    private Long accountId;
    @Schema(description = "用户编码，未删除范围内唯一")
    @NotBlank @Size(max = 64)
    private String code;
    @Schema(description = "用户名称")
    @NotBlank @Size(max = 100)
    private String name;
    @Schema(description = "头像地址")
    @Size(max = 512)
    private String avatar;
    @Schema(description = "备注")
    @Size(max = 500)
    private String remark;
}
