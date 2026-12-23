package com.miledock.module.system.service.permission;

import com.miledock.module.system.api.permission.dto.MenuNodeDTO;
import com.miledock.module.system.api.permission.dto.PermissionDTO;
import com.miledock.module.system.controller.admin.permission.vo.RoleMenuReqVO;
import com.miledock.module.system.controller.admin.permission.vo.UserRoleReqVO;
import com.miledock.module.user.api.user.UserChanging;
import com.miledock.module.user.api.user.dto.UserCreateReqDTO;

import java.util.List;

/** 授权管理。 */
public interface PermissionService {
    PermissionDTO info(long uid);

    List<String> effectiveRoles(long uid);

    List<String> effectivePermissions(long uid);

    List<MenuNodeDTO> tree(long uid);

    void bindDefault(long uid);

    void bootstrap(UserCreateReqDTO account);

    List<Long> roleIds(long userId);

    List<Long> menuIds(long roleId);

    void assignUser(UserRoleReqVO req);

    void assignRole(RoleMenuReqVO req);

    void changing(UserChanging event);
}
