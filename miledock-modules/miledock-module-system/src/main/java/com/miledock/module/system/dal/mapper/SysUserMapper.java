package com.miledock.module.system.dal.mapper;

import com.miledock.framework.mybatis.mapper.BaseMapperX;
import com.miledock.module.system.api.user.dto.UserBriefDTO;
import com.miledock.module.system.dal.dataobject.SysUserDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Collection;
import java.util.List;

/** 系统用户数据访问。统一账号由 auth_account 维护，此处仅维护业务资料与关联。 */
@Mapper
public interface SysUserMapper extends BaseMapperX<SysUserDO> {
    /** 按主键加行锁查询未删除用户，授权与状态变更时串行化。 */
    SysUserDO lockById(@Param("id") long id);

    /** 按统一账号查询未删除用户，未绑定时返回空。 */
    SysUserDO findByAccountId(@Param("accountId") long accountId);

    /** 校验统一账号是否存在且未删除，外部键完整性由服务层先行校验。 */
    boolean accountExists(@Param("accountId") long accountId);

    /** 统计启用中的超级管理员数量，用于防止移除最后一个超级管理员。 */
    long countEnabledSuperAdmins();

    /** 按主键批量查询未删除用户的简要信息，供其他模块展示账号归属。 */
    List<UserBriefDTO> listBriefByIds(@Param("ids") Collection<Long> ids);
}
