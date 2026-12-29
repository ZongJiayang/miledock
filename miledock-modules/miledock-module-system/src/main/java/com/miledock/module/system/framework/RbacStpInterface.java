package com.miledock.module.system.framework;

import cn.dev33.satoken.stp.StpInterface;
import com.miledock.module.system.service.permission.PermissionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Sa-Token 鉴权数据源：按登录ID解析角色与权限（优先 sys_user 主键，查不到时按统一账号回退）。
 * 用户停用或删除时有效集合为空；无数据库缓存，授权变更下次检查即生效。
 */
@Component
@RequiredArgsConstructor
public class RbacStpInterface implements StpInterface {
    private final PermissionService permissions;

    @Override
    public List<String> getPermissionList(Object loginId, String loginType) {
        Long userId = parseLoginId(loginId);
        if (userId == null || !permissions.isEnabledLogin(userId)) {
            return List.of();
        }
        return permissions.listPermissionCodesByLoginId(userId);
    }

    @Override
    public List<String> getRoleList(Object loginId, String loginType) {
        Long userId = parseLoginId(loginId);
        if (userId == null || !permissions.isEnabledLogin(userId)) {
            return List.of();
        }
        return permissions.listRoleCodesByLoginId(userId);
    }

    private Long parseLoginId(Object loginId) {
        if (loginId == null) {
            return null;
        }
        try {
            long value = Long.parseLong(loginId.toString());
            return value > 0 ? value : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
