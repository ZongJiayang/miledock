package com.miledock.module.gallery.controller.client.folder.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** 删除素材文件夹，仅解除归类，不删除文件夹中的素材。 */
public record GalleryFolderDeleteReqVO(
        @Schema(description = "文件夹主键")
        @NotNull @Positive Long id) {}
