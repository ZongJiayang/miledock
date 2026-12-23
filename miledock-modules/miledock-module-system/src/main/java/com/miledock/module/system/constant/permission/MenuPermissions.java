package com.miledock.module.system.constant.permission;

/** 菜单权限标识。 */
public final class MenuPermissions {
    private static final String PREFIX = "system:menu:";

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

    private MenuPermissions() {}
}
