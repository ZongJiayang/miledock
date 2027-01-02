package com.miledock.module.gallery.service.asset;

import java.time.OffsetDateTime;

/**
 * 管理端跨账号素材行数据，额外带出所属文件夹名称。
 * 字段顺序与 GalleryAssetMapper.xml 中的查询列顺序保持一致，供 MyBatis 按位置映射。
 */
public record GalleryAdminAssetRow(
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
        OffsetDateTime updateTime,
        String folderName) {}
