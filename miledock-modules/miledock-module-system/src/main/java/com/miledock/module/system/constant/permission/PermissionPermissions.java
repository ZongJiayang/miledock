package com.miledock.module.system.constant.permission;

/** 授权权限标识。 */
public final class PermissionPermissions {
    private static final String PREFIX = "system:permission:";

    /** 查询。 */
    public static final String QUERY = PREFIX + "query";

    /** 分配用户角色。 */
    public static final String ASSIGN_USER_ROLE = PREFIX + "assign-user-role";

    /** 分配角色菜单。 */
    public static final String ASSIGN_ROLE_MENU = PREFIX + "assign-role-menu";

    private PermissionPermissions() {}
}
