package com.miledock.module.gallery.controller.client.reference.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

/** 素材的一条使用位置记录。 */
public record GalleryReferenceRespVO(
        @Schema(description = "引用主键") Long id,
        @Schema(description = "素材主键") Long assetId,
        @Schema(description = "业务类型，如 space、app、storybook") String businessType,
        @Schema(description = "业务主 ID，如 wallpaper、应用编码") String businessId,
        @Schema(description = "业务对象 ID，如 home、icon、页面 ID") String businessObjectId,
        @Schema(description = "使用说明，如 我的空间：首页背景") String usageNote,
        @Schema(description = "引用建立时间") OffsetDateTime createTime) {}
