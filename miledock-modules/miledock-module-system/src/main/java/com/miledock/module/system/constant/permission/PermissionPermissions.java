package com.miledock.module.system.constant.permission;

/** 系统权限定义与授权分配权限。 */
public interface PermissionPermissions {
    String QUERY = "system:permission:query";
    String CREATE = "system:permission:create";
    String UPDATE = "system:permission:update";
    String DELETE = "system:permission:delete";
    String UPDATE_STATUS = "system:permission:update-status";
    String ASSIGN_USER_ROLE = "system:permission:assign-user-role";
    String ASSIGN_ROLE_PERMISSION = "system:permission:assign-role-permission";
}
