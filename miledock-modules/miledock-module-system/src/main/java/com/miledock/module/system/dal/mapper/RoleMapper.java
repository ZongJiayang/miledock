package com.miledock.module.system.dal.mapper;

import com.miledock.framework.mybatis.mapper.BaseMapperX;
import com.miledock.module.system.dal.dataobject.RoleDO;

import org.apache.ibatis.annotations.*;

import java.util.List;

/** 角色数据访问。 */
public interface RoleMapper extends BaseMapperX<RoleDO> {
    List<RoleDO> forUser(long uid);

    @Select("SELECT id FROM sys_role WHERE code='super_admin' AND NOT deleted FOR UPDATE")
    Long lock();
}
