package com.miledock.module.app.service.defaulttag;

import com.miledock.module.app.controller.admin.defaulttag.vo.DefaultTagCreateReqVO;
import com.miledock.module.app.controller.admin.defaulttag.vo.DefaultTagImportReqVO;
import com.miledock.module.app.controller.admin.defaulttag.vo.DefaultTagImportRespVO;
import com.miledock.module.app.controller.admin.defaulttag.vo.DefaultTagRespVO;
import com.miledock.module.app.controller.admin.defaulttag.vo.DefaultTagUpdateReqVO;
import com.miledock.module.app.controller.admin.defaulttag.vo.DefaultTagUpdateStatusReqVO;

import java.util.List;

/** 默认标签的维护与公开查询，默认标签用于首次进入桌面时的初始标签列表。 */
public interface DefaultTagService {

    /** 查询全部未删除的默认标签（含停用），按排序值升序。 */
    List<DefaultTagRespVO> list();

    /** 查询已启用且标记展示的默认标签，供未登录或首次登录的桌面初始化使用，按排序值升序。 */
    List<DefaultTagRespVO> listEnabled();

    /** 新增默认标签，网址重复时拒绝。 */
    DefaultTagRespVO create(DefaultTagCreateReqVO request);

    /** 整条更新默认标签的名称、网址、图标、底色、分组、排序与是否展示。 */
    void update(DefaultTagUpdateReqVO request);

    /** 启用或停用默认标签。 */
    void updateStatus(DefaultTagUpdateStatusReqVO request);

    /** 逻辑删除默认标签。 */
    void delete(long id);

    /** 批量导入默认标签，网址已存在或批次内重复的条目跳过。 */
    DefaultTagImportRespVO importTags(DefaultTagImportReqVO request);
}
