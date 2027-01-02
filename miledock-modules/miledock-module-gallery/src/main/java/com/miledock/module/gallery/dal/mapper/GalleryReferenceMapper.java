package com.miledock.module.gallery.dal.mapper;

import com.miledock.module.gallery.controller.client.reference.vo.GalleryReferenceRespVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** 素材引用读写：记录素材在业务位置的使用，同一业务位置只保留一条有效引用。 */
@Mapper
public interface GalleryReferenceMapper {

    /** 查询某张素材的全部有效引用，按建立时间升序。 */
    List<GalleryReferenceRespVO> listByAsset(@Param("ownerId") long ownerId, @Param("assetId") long assetId);

    /** 批量查询多张素材的有效引用，用于删除保护时汇总使用位置。 */
    List<GalleryReferenceRespVO> listByAssets(@Param("ownerId") long ownerId, @Param("assetIds") List<Long> assetIds);

    /** 管理端批量查询多张素材的有效引用，不限定账号。 */
    List<GalleryReferenceRespVO> listByAssetsForAdmin(@Param("assetIds") List<Long> assetIds);

    /** 查询指定业务位置当前的有效引用，不存在时返回 null。 */
    GalleryReferenceRespVO findAtPosition(@Param("ownerId") long ownerId,
                                          @Param("businessType") String businessType,
                                          @Param("businessId") String businessId,
                                          @Param("businessObjectId") String businessObjectId);

    /** 新建业务位置引用并返回记录。 */
    GalleryReferenceRespVO create(@Param("ownerId") long ownerId, @Param("assetId") long assetId,
                                  @Param("businessType") String businessType, @Param("businessId") String businessId,
                                  @Param("businessObjectId") String businessObjectId,
                                  @Param("usageNote") String usageNote);

    /** 同一业务位置替换为另一张素材或更新使用说明。 */
    int updatePosition(@Param("ownerId") long ownerId, @Param("id") long id, @Param("assetId") long assetId,
                       @Param("usageNote") String usageNote, @Param("operator") long operator);

    /** 逻辑删除指定业务位置的引用，返回受影响行数。 */
    int unbindPosition(@Param("ownerId") long ownerId, @Param("businessType") String businessType,
                       @Param("businessId") String businessId, @Param("businessObjectId") String businessObjectId,
                       @Param("operator") long operator);

    /** 逻辑删除某业务主下的全部引用，用于业务对象整体下线。 */
    int unbindBusiness(@Param("ownerId") long ownerId, @Param("businessType") String businessType,
                       @Param("businessId") String businessId, @Param("operator") long operator);
}
