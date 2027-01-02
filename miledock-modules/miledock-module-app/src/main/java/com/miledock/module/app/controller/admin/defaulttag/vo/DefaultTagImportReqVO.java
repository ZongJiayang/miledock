package com.miledock.module.app.controller.admin.defaulttag.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

/** 批量导入默认标签的请求体。 */
public record DefaultTagImportReqVO(
        @Schema(description = "待导入的默认标签，单次最多 500 条")
        @Valid @NotEmpty @Size(max = 500) List<DefaultTagCreateReqVO> tags) {}
