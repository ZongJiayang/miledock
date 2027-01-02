package com.miledock.module.gallery.service.admin;

import com.miledock.framework.common.page.PageResult;
import com.miledock.module.gallery.controller.admin.asset.vo.GalleryAdminAssetListReqVO;
import com.miledock.module.gallery.controller.admin.asset.vo.GalleryAdminAssetRespVO;
import com.miledock.module.gallery.controller.admin.asset.vo.GalleryAdminOwnerRespVO;
import com.miledock.module.gallery.controller.client.reference.vo.GalleryReferenceRespVO;
import com.miledock.module.gallery.service.asset.GalleryFile;

import java.util.List;

/** 系统管理素材管理：跨账号检索、查看与删除素材，并展示素材归属与引用信息。 */
public interface GalleryAdminService {
    /** 按账号、分类、格式与关键词分页查询所有账号的素材。 */
    PageResult<GalleryAdminAssetRespVO> page(GalleryAdminAssetListReqVO request);

    /** 查询拥有素材的账号列表，用于账号筛选。 */
    List<GalleryAdminOwnerRespVO> listOwners();

    /** 查询指定素材的全部使用位置，素材不存在时返回 404。 */
    List<GalleryReferenceRespVO> listReferences(long assetId);

    /** 跨账号批量删除素材；任一素材仍被引用时整批拒绝并返回具体使用位置。 */
    void delete(List<Long> ids);

    /** 读取任意账号的素材原图或缩略图内容，素材不存在时返回 404。 */
    GalleryFile loadFile(long id, boolean thumbnail);
}
