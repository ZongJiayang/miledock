package com.miledock.module.app.controller.admin.defaulttag.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** 删除默认标签的请求体。 */
public record DefaultTagDeleteReqVO(
        @Schema(description = "默认标签主键")
        @NotNull @Positive Long id) {}
