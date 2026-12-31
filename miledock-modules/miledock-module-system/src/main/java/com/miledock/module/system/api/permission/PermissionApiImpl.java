package com.miledock.module.system.api.permission;

import com.miledock.module.system.api.permission.dto.UserPermissionDTO;
import com.miledock.module.system.service.permission.PermissionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** RBAC 解析入口实现，直查数据库计算有效授权。 */
@Component
@RequiredArgsConstructor
public class PermissionApiImpl implements PermissionApi {
    private final PermissionService permissions;

    @Override
    public boolean isEnabledUser(Long userId) {
        return permissions.isEnabledUser(userId);
    }

    @Override
    public UserPermissionDTO getUserPermissions(Long userId) {
        return new UserPermissionDTO(permissions.listRoleCodesByUserId(userId), permissions.listPermissionCodesByUserId(userId));
    }

    @Override
    public UserPermissionDTO getPermissionsByAccountId(Long accountId) {
        return new UserPermissionDTO(permissions.listRoleCodesByAccountId(accountId), permissions.listPermissionCodesByAccountId(accountId));
    }
}
