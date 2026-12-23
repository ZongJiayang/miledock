package com.miledock.module.system.dal.mapper;

import com.miledock.framework.mybatis.mapper.BaseMapperX;
import com.miledock.module.system.dal.dataobject.RoleDO;
import com.miledock.module.user.api.role.RoleCodes;

import org.apache.ibatis.annotations.*;

import java.util.List;

/** 角色数据访问。 */
public interface RoleMapper extends BaseMapperX<RoleDO> {
    List<RoleDO> forUser(long uid);

    default Long lock() {
        return lockByCode(RoleCodes.SUPER_ADMIN);
    }

    @Select(
            "SELECT id FROM sys_role WHERE code=#{code} AND NOT deleted AND type='BUILTIN'"
                    + " AND status='ENABLED' FOR UPDATE")
    Long lockByCode(String code);
}
