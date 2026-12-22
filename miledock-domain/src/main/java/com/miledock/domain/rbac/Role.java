package com.miledock.domain.rbac;

import com.miledock.types.exception.BusinessException;

/**
 * 角色定义，以稳定编码关联权限和登录主体。
 * @param code 全局唯一的角色编码
 * @param name 展示名称
 * @param kind 管理类型，决定允许的维护入口与权限范围
 * @param enabled 是否参与当前请求的权限计算
 */
public record Role(String code, String name, Kind kind, boolean enabled) {
    /** 角色维护边界。 */
    public enum Kind {
        /** 部署 SQL 维护，可持有系统与业务权限。 */
        SYSTEM,
        /** 角色管理 API 维护，仅能持有业务权限。 */
        BUSINESS
    }

    /** 管理 API 的所有写操作必须先检查目标角色。 */
    public void requireBusiness() {
        if (kind != Kind.BUSINESS) throw new BusinessException("SYSTEM_ROLE_PROTECTED", "系统角色由部署 SQL 维护");
    }
}
