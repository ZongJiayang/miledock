package com.miledock.infrastructure.persistence.rbac;

import com.miledock.domain.rbac.RoleRepository;
import org.apache.ibatis.annotations.Mapper;

/** 通过同名 XML 实现角色仓储，查询条件直接使用登录主体与角色状态。 */
@Mapper
public interface RoleMapper extends RoleRepository {}
