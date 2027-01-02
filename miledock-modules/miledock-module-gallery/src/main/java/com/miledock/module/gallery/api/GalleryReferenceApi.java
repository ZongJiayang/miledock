package com.miledock.module.gallery.api;

import com.miledock.module.gallery.controller.client.reference.vo.GalleryReferenceBindReqVO;
import com.miledock.module.gallery.controller.client.reference.vo.GalleryReferenceRespVO;
import com.miledock.module.gallery.controller.client.reference.vo.GalleryReferenceUnbindReqVO;

import java.util.List;

/**
 * 图库供其他业务模块调用的引用接口：业务模块只登记业务类型与业务位置，
 * 图库模块不依赖具体业务表，素材删除前据此判断是否仍被使用。
 */
public interface GalleryReferenceApi {
    /** 在指定业务位置引用一张素材，同一位置重复绑定会替换原引用。 */
    GalleryReferenceRespVO bind(GalleryReferenceBindReqVO request);

    /** 解除指定业务位置的引用，重复解除视为成功。 */
    void unbind(GalleryReferenceUnbindReqVO request);

    /** 解除某个业务对象下的全部引用，用于业务对象删除或重置。 */
    void unbindByBusiness(String businessType, String businessId);

    /** 查询一张素材当前的全部使用位置，素材不属于当前账号时返回 404。 */
    List<GalleryReferenceRespVO> listByAsset(long assetId);
}
