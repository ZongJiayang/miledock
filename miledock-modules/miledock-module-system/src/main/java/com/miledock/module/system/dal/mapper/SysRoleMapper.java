package com.miledock.module.system.dal.mapper;

import com.miledock.framework.mybatis.mapper.BaseMapperX;
import com.miledock.module.system.dal.dataobject.SysRoleDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** RBAC 角色数据访问。 */
@Mapper
public interface SysRoleMapper extends BaseMapperX<SysRoleDO> {
    /** 按主键加行锁查询未删除角色。 */
    SysRoleDO lockById(@Param("id") long id);

    /** 按编码加行锁查询未删除角色，内置角色保护时使用。 */
    SysRoleDO lockByCode(@Param("code") String code);
}
