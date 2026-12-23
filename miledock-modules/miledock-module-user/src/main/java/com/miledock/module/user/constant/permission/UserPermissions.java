package com.miledock.module.user.constant.permission;

/** 用户权限标识。 */
public final class UserPermissions {
    private static final String PREFIX = "system:user:";

    /** 查询。 */
    public static final String QUERY = PREFIX + "query";

    /** 新增。 */
    public static final String CREATE = PREFIX + "create";

    /** 修改。 */
    public static final String UPDATE = PREFIX + "update";

    /** 删除。 */
    public static final String DELETE = PREFIX + "delete";

    /** 修改状态。 */
    public static final String UPDATE_STATUS = PREFIX + "update-status";

    /** 重置密码。 */
    public static final String RESET_PASSWORD = PREFIX + "reset-password";

    private UserPermissions() {}
}
