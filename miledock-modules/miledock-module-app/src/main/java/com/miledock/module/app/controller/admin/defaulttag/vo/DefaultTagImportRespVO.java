package com.miledock.module.app.controller.admin.defaulttag.vo;

import io.swagger.v3.oas.annotations.media.Schema;

/** 批量导入默认标签的结果统计。 */
public record DefaultTagImportRespVO(
        @Schema(description = "成功导入的标签数量") int created,
        @Schema(description = "因网址重复被跳过的标签数量") int skipped) {}
