package com.miledock.module.gallery.controller.client.reference.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 解除指定业务位置的素材引用。 */
public record GalleryReferenceUnbindReqVO(
        @Schema(description = "业务类型")
        @NotBlank @Pattern(regexp = "[a-z][a-z0-9_-]{0,31}") String businessType,
        @Schema(description = "业务主 ID，最多 128 个字符")
        @NotBlank @Size(max = 128) String businessId,
        @Schema(description = "业务对象 ID，最多 128 个字符")
        @NotBlank @Size(max = 128) String businessObjectId) {}
