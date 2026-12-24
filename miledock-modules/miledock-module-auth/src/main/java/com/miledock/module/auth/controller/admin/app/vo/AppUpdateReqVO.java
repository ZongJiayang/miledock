package com.miledock.module.auth.controller.admin.app.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** 更新应用资料请求。 */
public record AppUpdateReqVO(
        @Schema(description = "应用主键") @NotNull @Positive Long id,
        @Schema(description = "应用名称") @NotBlank @Size(max = 128) String name,
        @Schema(description = "应用说明，传空可清除") @Size(max = 500) String description) {}
