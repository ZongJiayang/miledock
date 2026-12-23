package com.miledock.module.system.dal.mapper;

import com.miledock.framework.mybatis.mapper.BaseMapperX;
import com.miledock.module.system.dal.dataobject.MenuDO;

import org.apache.ibatis.annotations.*;

import java.util.List;

/** 菜单权限数据访问。 */
public interface MenuMapper extends BaseMapperX<MenuDO> {
    List<MenuDO> granted(long uid);

    /** 读取现存权限标识供资源检查，含停用菜单。 */
    @Select("SELECT permission FROM sys_menu WHERE NOT deleted AND permission IS NOT NULL")
    List<String> selectPermissionCodes();
}
