package com.miledock.module.system.dal.mapper;

import com.miledock.framework.mybatis.mapper.BaseMapperX;
import com.miledock.module.system.dal.dataobject.SysMenuDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** 系统菜单数据访问。 */
@Mapper
public interface SysMenuMapper extends BaseMapperX<SysMenuDO> {
    /** 按主键加行锁查询未删除菜单。 */
    SysMenuDO lockById(@Param("id") long id);

    /** 按系统用户查询经角色授予的启用可见菜单。 */
    List<SysMenuDO> listByUserId(@Param("userId") long userId);

    /** 按统一账号查询经角色授予的启用可见菜单。 */
    List<SysMenuDO> listByAccountId(@Param("accountId") long accountId);
}
