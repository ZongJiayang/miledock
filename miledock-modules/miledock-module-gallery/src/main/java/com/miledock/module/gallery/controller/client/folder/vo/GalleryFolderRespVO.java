package com.miledock.module.gallery.controller.client.folder.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

/** 图库文件夹及其中素材数量。 */
public record GalleryFolderRespVO(
        @Schema(description = "文件夹主键") Long id,
        @Schema(description = "文件夹名称") String name,
        @Schema(description = "父文件夹 ID，0 表示根目录") Long parentId,
        @Schema(description = "默认分类标识，可空") String categoryCode,
        @Schema(description = "排序值，越小越靠前") Integer sort,
        @Schema(description = "文件夹内素材数量") long assetCount,
        @Schema(description = "创建时间") OffsetDateTime createTime,
        @Schema(description = "更新时间") OffsetDateTime updateTime) {}
