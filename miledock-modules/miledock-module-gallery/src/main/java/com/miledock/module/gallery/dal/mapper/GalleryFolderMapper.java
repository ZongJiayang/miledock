package com.miledock.module.gallery.dal.mapper;

import com.miledock.module.gallery.controller.client.folder.vo.GalleryFolderRespVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** 图库文件夹读写，所有操作均限定在文件夹所有者范围内。 */
@Mapper
public interface GalleryFolderMapper {

    /** 查询当前用户的全部文件夹，按排序值、主键升序，包含素材数量。 */
    List<GalleryFolderRespVO> listByOwner(@Param("ownerId") long ownerId);

    /** 按主键查询当前用户的文件夹，不存在时返回 null。 */
    GalleryFolderRespVO findById(@Param("ownerId") long ownerId, @Param("id") long id);

    /** 同一父级下重名的文件夹数量，编辑时排除自身。 */
    long countByName(@Param("ownerId") long ownerId, @Param("parentId") long parentId,
                     @Param("name") String name, @Param("excludeId") Long excludeId);

    /** 插入文件夹并返回数据库生成的记录。 */
    GalleryFolderRespVO create(@Param("ownerId") long ownerId, @Param("name") String name,
                               @Param("parentId") long parentId, @Param("categoryCode") String categoryCode,
                               @Param("sort") int sort);

    /** 更新文件夹名称、父级、默认分类与排序，返回受影响行数。 */
    int update(@Param("ownerId") long ownerId, @Param("id") long id, @Param("name") String name,
               @Param("parentId") long parentId, @Param("categoryCode") String categoryCode,
               @Param("sort") int sort);

    /** 删除文件夹时把直接子文件夹上移到被删除文件夹的原父级。 */
    int moveChildren(@Param("ownerId") long ownerId, @Param("sourceParentId") long sourceParentId,
                     @Param("targetParentId") long targetParentId, @Param("operator") long operator);

    /** 逻辑删除文件夹，返回受影响行数。 */
    int delete(@Param("ownerId") long ownerId, @Param("id") long id, @Param("operator") long operator);
}
