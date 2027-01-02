package com.miledock.module.gallery.controller.client.folder.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** 重命名文件夹或修改其父级、默认分类与排序。 */
public record GalleryFolderUpdateReqVO(
        @Schema(description = "文件夹主键")
        @NotNull @Positive Long id,
        @Schema(description = "文件夹名称，最多 32 个字符")
        @NotBlank @Size(max = 32) @Pattern(regexp = "[^<>\\p{Cc}\\p{Cf}]+") String name,
        @Schema(description = "父文件夹 ID，0 表示根目录")
        @Min(0) Long parentId,
        @Schema(description = "默认分类标识，可省略")
        @Pattern(regexp = "[a-z0-9_-]{1,32}") String categoryCode,
        @Schema(description = "排序值，0 到 9999")
        @Min(0) @Max(9999) Integer sort) {}
