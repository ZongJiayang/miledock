package com.miledock.module.app.dal.mapper;

import com.miledock.module.app.controller.client.center.vo.CenterAppRespVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** 按当前账号读写业务模块共用的应用记录。 */
@Mapper
public interface AppCenterMapper {

    /** 查询指定账号尚未删除且已关联应用中心的应用。 */
    List<CenterAppRespVO> listByOwner(@Param("ownerId") long ownerId);

    /** 插入应用并返回数据库生成的时间和状态。 */
    CenterAppRespVO create(@Param("ownerId") long ownerId, @Param("appCode") String appCode,
                           @Param("centerCode") String centerCode, @Param("name") String name,
                           @Param("description") String description, @Param("appearanceJson") String appearanceJson);

    /** 仅更新指定所有者未删除应用的资料，返回保存后的卡片。 */
    CenterAppRespVO updateProfile(@Param("ownerId") long ownerId, @Param("centerCode") String centerCode,
                                  @Param("name") String name, @Param("description") String description,
                                  @Param("appearanceJson") String appearanceJson);

    /** 切换应用启停状态，返回更新后的卡片；应用不存在或不属于当前账号时返回空。 */
    CenterAppRespVO updateStatus(@Param("ownerId") long ownerId, @Param("centerCode") String centerCode,
                                 @Param("status") String status);

    /** 发布或取消发布应用，返回更新后的卡片；应用不存在或不属于当前账号时返回空。 */
    CenterAppRespVO updatePublished(@Param("ownerId") long ownerId, @Param("centerCode") String centerCode,
                                    @Param("published") boolean published);

    /** 删除指定所有者的应用记录并清除网页正文与资源，返回受影响的应用数量。 */
    int deleteByOwnerAndCenter(@Param("ownerId") long ownerId, @Param("centerCode") String centerCode);
}
