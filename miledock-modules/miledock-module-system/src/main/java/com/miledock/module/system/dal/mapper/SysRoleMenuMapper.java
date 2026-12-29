package com.miledock.module.system.dal.mapper;

import com.miledock.framework.mybatis.mapper.BaseMapperX;
import com.miledock.module.system.dal.dataobject.SysRoleMenuDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** 角色菜单关联数据访问。 */
@Mapper
public interface SysRoleMenuMapper extends BaseMapperX<SysRoleMenuDO> {
    /** 批量插入角色菜单关联，调用方须先去重并校验菜单存在。 */
    int insertAll(@Param("roleId") long roleId, @Param("menuIds") List<Long> menuIds, @Param("creator") Long creator);

    /** 按角色逻辑删除全部现行关联，整体替换授权时使用。 */
    int deleteAllByRoleId(@Param("roleId") long roleId, @Param("actor") Long actor);

    /** 按菜单逻辑删除全部现行关联，删除菜单时清理绑定。 */
    int deleteAllByMenuId(@Param("menuId") long menuId, @Param("actor") Long actor);
}
