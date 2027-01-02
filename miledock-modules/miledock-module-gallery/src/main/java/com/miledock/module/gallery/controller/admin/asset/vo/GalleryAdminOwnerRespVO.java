package com.miledock.module.gallery.controller.admin.asset.vo;

import io.swagger.v3.oas.annotations.media.Schema;

/** 系统管理素材页的账号筛选项。 */
public record GalleryAdminOwnerRespVO(
        @Schema(description = "所属平台用户 ID") Long ownerId,
        @Schema(description = "所属账号名称，账号已删除时为空") String ownerName,
        @Schema(description = "所属账号编码，账号已删除时为空") String ownerCode,
        @Schema(description = "该账号拥有的素材数量") long assetCount) {}
