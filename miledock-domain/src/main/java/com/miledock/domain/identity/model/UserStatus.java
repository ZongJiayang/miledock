package com.miledock.domain.identity.model;

/** 业务用户资料的启用状态，与管理员会话有效期独立。 */
public enum UserStatus {
    /** 用户资料处于启用状态，也是创建时的初始值。 */
    ENABLED,
    /** 用户资料已禁用，仍可按标识查询。 */
    DISABLED
}
