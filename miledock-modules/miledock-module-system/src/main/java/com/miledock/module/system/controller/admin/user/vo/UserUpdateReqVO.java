package com.miledock.module.system.controller.admin.user.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** 编辑系统用户请求。编码与统一账号创建后固定。 */
@Getter
@Setter
public class UserUpdateReqVO {
    @Schema(description = "用户主键")
    @NotNull @Positive
    private Long id;
    @Schema(description = "用户名称")
    @NotBlank @Size(max = 100)
    private String name;
    @Schema(description = "头像地址，传空可清除")
    @Size(max = 512)
    private String avatar;
    @Schema(description = "备注，传空可清除")
    @Size(max = 500)
    private String remark;
}
