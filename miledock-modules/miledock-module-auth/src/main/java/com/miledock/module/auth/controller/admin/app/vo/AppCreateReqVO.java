package com.miledock.module.auth.controller.admin.app.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 登记应用请求。 */
public record AppCreateReqVO(
        @Schema(description = "应用编码，创建后固定") @NotBlank
                @Pattern(regexp = "[a-z][a-z0-9-]{0,63}") String appCode,
        @Schema(description = "应用名称") @NotBlank @Size(max = 128) String name,
        @Schema(description = "应用说明") @Size(max = 500) String description) {}
