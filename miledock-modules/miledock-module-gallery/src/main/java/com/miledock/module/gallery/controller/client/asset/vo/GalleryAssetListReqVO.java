package com.miledock.module.gallery.controller.client.asset.vo;

import com.miledock.framework.common.page.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

/** 图库素材列表查询条件，分类编码使用 all 表示全部、uncategorized 表示未分类。 */
@Getter
@Setter
public class GalleryAssetListReqVO extends PageParam {
    @Schema(description = "按名称或原始文件名搜索")
    private String keyword;

    @Schema(description = "分类编码；all 表示全部，uncategorized 表示未分类")
    private String category;

    @Schema(description = "按文件夹筛选，可省略")
    private Long folderId;

    @Schema(description = "按图片格式筛选：PNG、JPEG、WEBP、GIF、SVG")
    private String fileType;

    @Schema(description = "排序方式：newest 最新上传、oldest 最早上传、name 按名称")
    private String sort;
}
