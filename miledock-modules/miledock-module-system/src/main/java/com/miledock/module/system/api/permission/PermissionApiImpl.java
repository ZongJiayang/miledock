package com.miledock.module.system.api.permission;

import com.miledock.module.system.api.permission.dto.MenuNodeDTO;
import com.miledock.module.system.api.permission.dto.PermissionDTO;
import com.miledock.module.system.service.permission.PermissionService;
import com.miledock.module.user.api.user.dto.UserCreateReqDTO;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

import java.util.List;

/** 授权服务入口。 */
@Service
@RequiredArgsConstructor
public class PermissionApiImpl implements PermissionApi {
    private final PermissionService service;

    @Override
    public PermissionDTO info(long uid) {
        return service.info(uid);
    }

    @Override
    public List<MenuNodeDTO> tree(long uid) {
        return service.tree(uid);
    }

    @Override
    public void bindDefault(long uid) {
        service.bindDefault(uid);
    }

    @Override
    public void bootstrap(UserCreateReqDTO account) {
        service.bootstrap(account);
    }
}
