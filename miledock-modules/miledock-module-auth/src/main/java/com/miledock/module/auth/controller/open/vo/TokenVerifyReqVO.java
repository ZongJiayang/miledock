package com.miledock.module.auth.controller.open.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Getter;
import lombok.Setter;

/** 验票请求，令牌由统一请求头传入。 */
@Getter
@Setter
public class TokenVerifyReqVO {

    @Schema(description = "由接入方按实际资源路由确定的目标应用")
    @NotBlank
    @Pattern(regexp = "[A-Za-z][A-Za-z0-9_-]{0,63}")
    private String appCode;
}
