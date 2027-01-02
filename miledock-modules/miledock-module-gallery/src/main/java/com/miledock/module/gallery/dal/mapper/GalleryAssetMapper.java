package com.miledock.module.gallery.dal.mapper;

import com.miledock.module.gallery.service.asset.GalleryAdminAssetRow;
import com.miledock.module.gallery.service.asset.GalleryAdminOwnerRow;
import com.miledock.module.gallery.service.asset.GalleryAssetRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** 图库素材表读写，所有查询均限定在素材所有者范围内。 */
@Mapper
public interface GalleryAssetMapper {

    /** 按条件分页查询素材，categoryJson 为空时不按分类过滤。 */
    List<GalleryAssetRow> list(@Param("ownerId") long ownerId, @Param("keyword") String keyword,
                               @Param("fileType") String fileType, @Param("folderId") Long folderId,
                               @Param("categoryJson") String categoryJson, @Param("uncategorized") boolean uncategorized,
                               @Param("sort") String sort, @Param("offset") long offset, @Param("limit") long limit);

    /** 统计符合筛选条件的素材总数。 */
    long count(@Param("ownerId") long ownerId, @Param("keyword") String keyword,
               @Param("fileType") String fileType, @Param("folderId") Long folderId,
               @Param("categoryJson") String categoryJson, @Param("uncategorized") boolean uncategorized);

    /** 按主键查询当前用户的素材，不存在或不属于该用户时返回 null。 */
    GalleryAssetRow findById(@Param("ownerId") long ownerId, @Param("id") long id);

    /** 批量查询当前用户的素材，用于删除前校验与引用检查。 */
    List<GalleryAssetRow> listByIds(@Param("ownerId") long ownerId, @Param("ids") List<Long> ids);

    /** 插入素材记录并返回数据库生成的完整行。 */
    GalleryAssetRow create(@Param("ownerId") long ownerId, @Param("name") String name,
                           @Param("originalFileName") String originalFileName, @Param("fileType") String fileType,
                           @Param("mimeType") String mimeType, @Param("fileSize") long fileSize,
                           @Param("width") int width, @Param("height") int height,
                           @Param("categoryCodesJson") String categoryCodesJson, @Param("folderId") Long folderId,
                           @Param("storageKey") String storageKey, @Param("thumbnailKey") String thumbnailKey,
                           @Param("sourceAssetId") Long sourceAssetId);

    /** 更新素材名称、分类与所属文件夹，返回受影响行数。 */
    int update(@Param("ownerId") long ownerId, @Param("id") long id, @Param("name") String name,
               @Param("categoryCodesJson") String categoryCodesJson, @Param("folderId") Long folderId);

    /** 批量逻辑删除素材，返回受影响行数。 */
    int markDeleted(@Param("ownerId") long ownerId, @Param("ids") List<Long> ids, @Param("operator") long operator);

    /** 删除文件夹时把其中的素材移出文件夹，素材本身保留。 */
    int clearFolder(@Param("ownerId") long ownerId, @Param("folderId") long folderId,
                    @Param("operator") long operator);

    /** 管理端跨账号分页查询素材，ownerId 为空时不限制账号。 */
    List<GalleryAdminAssetRow> listForAdmin(@Param("ownerId") Long ownerId, @Param("keyword") String keyword,
                                            @Param("fileType") String fileType, @Param("categoryJson") String categoryJson,
                                            @Param("uncategorized") boolean uncategorized, @Param("sort") String sort,
                                            @Param("offset") long offset, @Param("limit") long limit);

    /** 管理端跨账号统计素材总数。 */
    long countForAdmin(@Param("ownerId") Long ownerId, @Param("keyword") String keyword,
                       @Param("fileType") String fileType, @Param("categoryJson") String categoryJson,
                       @Param("uncategorized") boolean uncategorized);

    /** 管理端按主键批量查询素材，不限定账号。 */
    List<GalleryAdminAssetRow> listByIdsForAdmin(@Param("ids") List<Long> ids);

    /** 管理端按主键查询单张素材，不限定账号。 */
    GalleryAdminAssetRow findByIdForAdmin(@Param("id") long id);

    /** 查询拥有素材的账号及素材数量，用于管理端账号筛选。 */
    List<GalleryAdminOwnerRow> listOwners();

    /** 管理端跨账号逻辑删除素材，返回受影响行数。 */
    int markDeletedForAdmin(@Param("ids") List<Long> ids, @Param("operator") long operator);
}
