package com.miledock.module.system.dal.mapper;

import com.miledock.framework.mybatis.mapper.BaseMapperX;
import com.miledock.module.system.dal.dataobject.SysPermissionDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** RBAC 权限数据访问，含按用户与账号联查有效授权的查询。 */
@Mapper
public interface SysPermissionMapper extends BaseMapperX<SysPermissionDO> {
    /** 按主键加行锁查询未删除权限。 */
    SysPermissionDO lockById(@Param("id") long id);

    /** 按用户查询有效角色编码（用户、角色均须启用且未删除）。 */
    List<String> listRoleCodesByUserId(@Param("userId") long userId);

    /** 按用户查询有效权限编码（用户、角色、权限均须启用且未删除）。 */
    List<String> listPermissionCodesByUserId(@Param("userId") long userId);

    /** 按统一账号查询有效权限编码，供已认证账号解析使用。 */
    List<String> listPermissionCodesByAccountId(@Param("accountId") long accountId);

    /** 按统一账号查询有效角色编码，供已认证账号解析使用。 */
    List<String> listRoleCodesByAccountId(@Param("accountId") long accountId);
}
