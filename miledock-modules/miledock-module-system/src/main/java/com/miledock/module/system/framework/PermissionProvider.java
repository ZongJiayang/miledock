package com.miledock.module.system.framework;

import cn.dev33.satoken.stp.StpInterface;

import com.miledock.module.system.service.permission.PermissionService;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

import java.util.List;

/** Sa-Token 每次授权均读取已提交的当前权限。 */
@Component
@RequiredArgsConstructor
public class PermissionProvider implements StpInterface {
    private final PermissionService permissions;

    public List<String> getRoleList(Object id, String type) {
        return permissions.info(Long.parseLong(id.toString())).roles();
    }

    public List<String> getPermissionList(Object id, String type) {
        return permissions.info(Long.parseLong(id.toString())).permissions();
    }
}
