package com.miledock.module.gallery.service.folder;

import com.miledock.module.gallery.controller.client.folder.vo.GalleryFolderCreateReqVO;
import com.miledock.module.gallery.controller.client.folder.vo.GalleryFolderRespVO;
import com.miledock.module.gallery.controller.client.folder.vo.GalleryFolderUpdateReqVO;

import java.util.List;

/** 图库文件夹：只做素材归类，删除文件夹不删除素材。 */
public interface GalleryFolderService {
    /** 查询当前账号的全部文件夹及素材数量。 */
    List<GalleryFolderRespVO> list();

    /** 新建文件夹，同父级下名称不可重复。 */
    GalleryFolderRespVO create(GalleryFolderCreateReqVO request);

    /** 重命名或调整文件夹父级、默认分类与排序。 */
    void update(GalleryFolderUpdateReqVO request);

    /** 删除文件夹，其中素材移出文件夹、子文件夹上移到原父级。 */
    void delete(long id);
}
