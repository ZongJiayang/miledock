package com.miledock.module.app.controller.client.center.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 启用或停用我的应用，应用编码仅用于定位记录。 */
public record CenterAppStatusReqVO(
        @Schema(description = "应用中心编码，最多 64 个字符")
        @NotBlank @Size(max = 64) String appCode,
        @Schema(description = "目标状态：ENABLED 启用、DISABLED 停用")
        @NotBlank @Pattern(regexp = "ENABLED|DISABLED") String status) {}
