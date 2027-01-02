package com.miledock.module.gallery.controller.admin.asset.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;

/** 管理端批量删除素材；任意素材仍被引用时整批拒绝并返回具体使用位置。 */
public record GalleryAdminAssetDeleteReqVO(
        @Schema(description = "要删除的素材主键列表，最多 100 个")
        @NotEmpty @Size(max = 100) List<@NotNull @Positive Long> ids) {}
