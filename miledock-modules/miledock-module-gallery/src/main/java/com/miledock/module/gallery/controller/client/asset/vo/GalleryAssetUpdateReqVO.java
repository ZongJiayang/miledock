package com.miledock.module.gallery.controller.client.asset.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;

/** 修改素材名称、分类与所属文件夹：传空分类数组表示未分类，folderId 为空表示移出文件夹。 */
public record GalleryAssetUpdateReqVO(
        @Schema(description = "素材主键")
        @NotNull @Positive Long id,
        @Schema(description = "素材名称，最多 128 个字符")
        @NotBlank @Size(max = 128) @Pattern(regexp = "[^<>\\p{Cc}\\p{Cf}]+") String name,
        @Schema(description = "分类编码列表，最多 8 个，可同时属于多个分类")
        @Size(max = 8) List<@Pattern(regexp = "[a-z0-9_-]{1,32}") String> categoryCodes,
        @Schema(description = "所属文件夹 ID，为空表示移出文件夹")
        @Positive Long folderId) {}
