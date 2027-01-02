package com.miledock.module.gallery.controller.client.folder.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 新建素材文件夹。 */
public record GalleryFolderCreateReqVO(
        @Schema(description = "文件夹名称，最多 32 个字符")
        @NotBlank @Size(max = 32) @Pattern(regexp = "[^<>\\p{Cc}\\p{Cf}]+") String name,
        @Schema(description = "父文件夹 ID，0 或省略表示根目录")
        @Min(0) Long parentId,
        @Schema(description = "默认分类标识，可省略")
        @Pattern(regexp = "[a-z0-9_-]{1,32}") String categoryCode,
        @Schema(description = "排序值，0 到 9999")
        @Min(0) @Max(9999) Integer sort) {}
