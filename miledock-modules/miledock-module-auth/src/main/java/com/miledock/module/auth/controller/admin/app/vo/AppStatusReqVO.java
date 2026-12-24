package com.miledock.module.auth.controller.admin.app.vo;

import com.miledock.framework.common.enums.CommonStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** 修改应用启停状态请求。 */
public record AppStatusReqVO(
        @Schema(description = "应用主键") @NotNull @Positive Long id,
        @Schema(description = "目标状态") @NotNull CommonStatusEnum status) {}
