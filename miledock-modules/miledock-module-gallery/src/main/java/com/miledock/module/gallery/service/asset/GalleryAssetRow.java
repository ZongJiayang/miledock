package com.miledock.module.gallery.service.asset;

import java.time.OffsetDateTime;

/** 素材表行数据，分类编码以 JSON 文本读取后转换为列表，存储键不直接返回前端。 */
public record GalleryAssetRow(
        Long id,
        Long ownerId,
        String name,
        String originalFileName,
        String fileType,
        String mimeType,
        Long fileSize,
        Integer width,
        Integer height,
        String categoryCodesJson,
        Long folderId,
        String storageKey,
        String thumbnailKey,
        String status,
        Long sourceAssetId,
        Long referenceCount,
        OffsetDateTime createTime,
        OffsetDateTime updateTime) {}
