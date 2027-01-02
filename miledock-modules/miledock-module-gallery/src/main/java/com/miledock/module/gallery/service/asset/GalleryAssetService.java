package com.miledock.module.gallery.service.asset;

import com.miledock.framework.common.page.PageResult;
import com.miledock.module.gallery.controller.client.asset.vo.GalleryAssetDeleteReqVO;
import com.miledock.module.gallery.controller.client.asset.vo.GalleryAssetListReqVO;
import com.miledock.module.gallery.controller.client.asset.vo.GalleryAssetRespVO;
import com.miledock.module.gallery.controller.client.asset.vo.GalleryAssetUpdateReqVO;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/** 图库素材：上传、检索、编辑、删除保护与鉴权读取。 */
public interface GalleryAssetService {
    /** 按关键词、分类、文件夹、格式与排序分页查询当前账号的素材。 */
    PageResult<GalleryAssetRespVO> list(GalleryAssetListReqVO request);

    /** 查询单张素材，素材不属于当前账号时返回 404。 */
    GalleryAssetRespVO get(long id);

    /** 批量上传图片并保存原图、缩略图与元数据，可选同时归类到分类和文件夹。 */
    List<GalleryAssetRespVO> upload(List<MultipartFile> files, List<MultipartFile> thumbnails,
                                    List<String> categoryCodes, Long folderId, Long sourceAssetId);

    /** 修改素材名称、分类与文件夹。 */
    GalleryAssetRespVO update(GalleryAssetUpdateReqVO request);

    /** 批量删除素材；任一素材仍被引用时整批拒绝并说明具体使用位置。 */
    void delete(List<Long> ids);

    /** 读取素材原图或缩略图内容，校验素材归属当前账号。 */
    GalleryFile loadFile(long id, boolean thumbnail);
}
