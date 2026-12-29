package com.miledock.module.system.dal.mapper;

import com.miledock.framework.mybatis.mapper.BaseMapperX;
import com.miledock.module.system.dal.dataobject.SysRolePermissionDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** 角色权限关联数据访问。 */
@Mapper
public interface SysRolePermissionMapper extends BaseMapperX<SysRolePermissionDO> {
    /** 批量插入角色权限关联，调用方须先去重并校验权限存在。 */
    int insertAll(@Param("roleId") long roleId, @Param("permissionIds") List<Long> permissionIds, @Param("creator") Long creator);

    /** 按角色逻辑删除全部现行关联，整体替换授权时使用。 */
    int deleteAllByRoleId(@Param("roleId") long roleId, @Param("actor") Long actor);

    /** 按权限逻辑删除全部现行关联，删除权限时清理绑定。 */
    int deleteAllByPermissionId(@Param("permissionId") long permissionId, @Param("actor") Long actor);
}
