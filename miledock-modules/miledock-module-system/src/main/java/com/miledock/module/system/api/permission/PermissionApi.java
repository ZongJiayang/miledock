package com.miledock.module.system.api.permission;

import com.miledock.module.system.api.permission.dto.UserPermissionDTO;

/** 供其他模块在可信服务端调用的 RBAC 解析入口。 */
public interface PermissionApi {
    /** 按平台用户主键确认用户存在且已启用。 */
    boolean isEnabledUser(Long userId);
    /** 按系统用户主键解析有效角色与权限。 */
    UserPermissionDTO getUserPermissions(Long userId);
    /** 按统一账号解析有效角色与权限，供已认证会话校验使用。 */
    UserPermissionDTO getPermissionsByAccountId(Long accountId);
}
