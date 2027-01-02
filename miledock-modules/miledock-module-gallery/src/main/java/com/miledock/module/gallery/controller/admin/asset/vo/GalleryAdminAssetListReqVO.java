package com.miledock.module.gallery.controller.admin.asset.vo;

import com.miledock.framework.common.page.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

/** 系统管理素材列表查询条件：可按账号、空间分类、格式筛选。 */
@Getter
@Setter
public class GalleryAdminAssetListReqVO extends PageParam {
    @Schema(description = "按素材名称或原始文件名搜索")
    private String keyword;

    @Schema(description = "按所属平台用户 ID 筛选，可省略")
    private Long ownerId;

    @Schema(description = "分类编码；all 表示全部，uncategorized 表示未分类")
    private String category;

    @Schema(description = "按图片格式筛选：PNG、JPEG、WEBP、GIF、SVG")
    private String fileType;

    @Schema(description = "排序方式：newest 最新上传、oldest 最早、name 按名称")
    private String sort;
}
