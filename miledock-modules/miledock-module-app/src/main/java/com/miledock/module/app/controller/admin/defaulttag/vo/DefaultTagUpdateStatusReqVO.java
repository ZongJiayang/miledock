package com.miledock.module.app.controller.admin.defaulttag.vo;

import com.miledock.framework.common.enums.CommonStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** 启用或停用默认标签的请求体。 */
public record DefaultTagUpdateStatusReqVO(
        @Schema(description = "默认标签主键")
        @NotNull @Positive Long id,
        @Schema(description = "目标状态：ENABLED 启用、DISABLED 停用")
        @NotNull CommonStatusEnum status) {}
