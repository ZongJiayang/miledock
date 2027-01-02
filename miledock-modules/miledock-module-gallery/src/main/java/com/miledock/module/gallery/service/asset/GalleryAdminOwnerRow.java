package com.miledock.module.gallery.service.asset;

/** 管理端账号筛选选项：拥有素材的平台账号及其素材数量。 */
public record GalleryAdminOwnerRow(Long ownerId, Long assetCount) {}
