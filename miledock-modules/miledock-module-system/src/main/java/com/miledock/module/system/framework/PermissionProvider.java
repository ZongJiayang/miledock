package com.miledock.module.system.framework;

import cn.dev33.satoken.stp.StpInterface;
import cn.dev33.satoken.stp.StpUtil;

import com.miledock.module.system.service.permission.PermissionService;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

import java.util.List;

/** Sa-Token 每次授权均读取已提交的当前权限。 */
@Component
@RequiredArgsConstructor
public class PermissionProvider implements StpInterface {
    private final PermissionService permissions;

    @Override
    public List<String> getRoleList(Object id, String type) {
        Long uid = userId(id, type);
        return uid == null ? List.of() : permissions.effectiveRoles(uid);
    }

    @Override
    public List<String> getPermissionList(Object id, String type) {
        Long uid = userId(id, type);
        return uid == null ? List.of() : permissions.effectivePermissions(uid);
    }

    private static Long userId(Object id, String type) {
        if (id == null || !StpUtil.getLoginType().equals(type)) return null;
        try {
            long uid = Long.parseLong(id.toString());
            return uid > 0 ? uid : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
