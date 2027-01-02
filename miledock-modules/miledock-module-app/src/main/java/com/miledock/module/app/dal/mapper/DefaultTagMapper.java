package com.miledock.module.app.dal.mapper;

import com.miledock.module.app.controller.admin.defaulttag.vo.DefaultTagRespVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** 默认标签的读写，供后台管理与首次进入桌面时读取。 */
@Mapper
public interface DefaultTagMapper {

    /** 查询尚未删除的全部默认标签，按排序值、主键升序。 */
    List<DefaultTagRespVO> listAll();

    /** 查询已启用、展示且未删除的默认标签，供桌面初始化使用，按排序值、主键升序。 */
    List<DefaultTagRespVO> listEnabled();

    /** 按主键查询未删除的默认标签，不存在时返回 null。 */
    DefaultTagRespVO findById(@Param("id") long id);

    /** 统计相同网址的标签数量，编辑时排除自身。 */
    long countByUrl(@Param("url") String url, @Param("excludeId") Long excludeId);

    /** 插入默认标签并返回数据库生成的记录，新标签默认为启用状态。 */
    DefaultTagRespVO create(@Param("name") String name, @Param("url") String url, @Param("icon") String icon,
                            @Param("color") String color, @Param("groupName") String groupName,
                            @Param("sort") int sort, @Param("visible") boolean visible,
                            @Param("operator") String operator);

    /** 整条更新默认标签的名称、网址、图标、底色、分组、排序与是否展示，不改变启停状态，返回受影响行数。 */
    int update(@Param("id") long id, @Param("name") String name, @Param("url") String url,
               @Param("icon") String icon, @Param("color") String color, @Param("groupName") String groupName,
               @Param("sort") int sort, @Param("visible") boolean visible, @Param("operator") String operator);

    /** 更新默认标签的启停状态，返回受影响行数。 */
    int updateStatus(@Param("id") long id, @Param("status") String status, @Param("operator") String operator);

    /** 逻辑删除默认标签，返回受影响行数。 */
    int delete(@Param("id") long id, @Param("operator") String operator);
}
