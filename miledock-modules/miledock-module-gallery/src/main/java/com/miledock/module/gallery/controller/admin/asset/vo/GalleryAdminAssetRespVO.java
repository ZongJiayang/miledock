package com.miledock.module.gallery.controller.admin.asset.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;
import java.util.List;

/** 系统管理素材列表与详情返回的信息，额外包含所属账号与文件夹名称。 */
public record GalleryAdminAssetRespVO(
        @Schema(description = "素材主键") Long id,
        @Schema(description = "所属平台用户 ID") Long ownerId,
        @Schema(description = "所属账号名称，账号已删除时为空") String ownerName,
        @Schema(description = "所属账号编码，账号已删除时为空") String ownerCode,
        @Schema(description = "素材名称") String name,
        @Schema(description = "上传时的原始文件名") String originalFileName,
        @Schema(description = "图片格式：PNG、JPEG、WEBP、GIF、SVG") String fileType,
        @Schema(description = "图片 MIME 类型") String mimeType,
        @Schema(description = "文件大小，单位字节") Long fileSize,
        @Schema(description = "图片宽度，单位像素；SVG 无法识别时为 0") Integer width,
        @Schema(description = "图片高度，单位像素；SVG 无法识别时为 0") Integer height,
        @Schema(description = "所属分类编码列表，可同时属于多个分类") List<String> categoryCodes,
        @Schema(description = "所属文件夹 ID，未归类时为空") Long folderId,
        @Schema(description = "所属文件夹名称，文件夹已删除时为空") String folderName,
        @Schema(description = "裁剪等派生素材的源素材 ID，可空") Long sourceAssetId,
        @Schema(description = "素材状态：ACTIVE 可用、DELETED 已删除") String status,
        @Schema(description = "当前被引用的业务位置数量") long referenceCount,
        @Schema(description = "上传时间") OffsetDateTime createTime,
        @Schema(description = "更新时间") OffsetDateTime updateTime) {}
