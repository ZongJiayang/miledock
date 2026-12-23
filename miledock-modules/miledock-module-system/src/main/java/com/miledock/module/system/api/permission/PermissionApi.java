package com.miledock.module.system.api.permission;

import com.miledock.module.system.api.permission.dto.MenuNodeDTO;
import com.miledock.module.system.api.permission.dto.PermissionDTO;
import com.miledock.module.user.api.user.dto.UserCreateReqDTO;

import java.util.List;

/** 跨模块授权接口。 */
public interface PermissionApi {
    PermissionDTO info(long uid);

    List<MenuNodeDTO> tree(long uid);

    void bindDefault(long uid);

    void bootstrap(UserCreateReqDTO account);
}
