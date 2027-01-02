package com.miledock.module.gallery.controller.client.reference.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** 在指定业务位置引用一张素材；同一位置再次绑定会替换原引用。 */
public record GalleryReferenceBindReqVO(
        @Schema(description = "素材主键")
        @NotNull @Positive Long assetId,
        @Schema(description = "业务类型，小写字母开头，如 space、app、storybook")
        @NotBlank @Pattern(regexp = "[a-z][a-z0-9_-]{0,31}") String businessType,
        @Schema(description = "业务主 ID，最多 128 个字符")
        @NotBlank @Size(max = 128) String businessId,
        @Schema(description = "业务对象 ID，最多 128 个字符")
        @NotBlank @Size(max = 128) String businessObjectId,
        @Schema(description = "使用说明，如 我的空间：首页背景，最多 200 个字符")
        @Size(max = 200) String usageNote) {}
