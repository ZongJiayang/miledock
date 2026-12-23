package com.miledock.module.system.dal.mapper;

import com.miledock.framework.mybatis.mapper.BaseMapperX;
import com.miledock.module.system.dal.dataobject.RoleMenuDO;

import org.apache.ibatis.annotations.Param;

import java.util.Set;

/** 关系批量写入。 */
public interface RoleMenuMapper extends BaseMapperX<RoleMenuDO> {
    void insertAll(
            @Param("owner") long owner,
            @Param("ids") Set<Long> ids,
            @Param("creator") Long creator);
}
