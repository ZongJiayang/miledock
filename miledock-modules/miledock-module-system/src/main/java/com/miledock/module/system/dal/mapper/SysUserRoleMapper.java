package com.miledock.module.system.dal.mapper;

import com.miledock.framework.mybatis.mapper.BaseMapperX;
import com.miledock.module.system.dal.dataobject.SysUserRoleDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** 用户角色关联数据访问。 */
@Mapper
public interface SysUserRoleMapper extends BaseMapperX<SysUserRoleDO> {
    /** 批量插入用户角色关联，调用方须先去重并校验角色存在。 */
    int insertAll(@Param("userId") long userId, @Param("roleIds") List<Long> roleIds, @Param("creator") Long creator);

    /** 按用户逻辑删除全部现行关联，整体替换授权时使用。 */
    int deleteAllByUserId(@Param("userId") long userId, @Param("actor") Long actor);

    /** 按角色逻辑删除全部现行关联，删除角色时清理绑定。 */
    int deleteAllByRoleId(@Param("roleId") long roleId, @Param("actor") Long actor);
}
