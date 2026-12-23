package com.miledock.module.auth.service.auth;

import com.miledock.module.auth.controller.client.auth.vo.LoginReqVO;
import com.miledock.module.auth.controller.client.auth.vo.LoginRespVO;
import com.miledock.module.auth.controller.client.auth.vo.RegisterReqVO;
import com.miledock.module.system.api.permission.dto.MenuNodeDTO;
import com.miledock.module.system.api.permission.dto.PermissionDTO;
import com.miledock.module.user.api.user.dto.UserRespDTO;

import java.util.List;

/** 认证与登录会话。 */
public interface AuthService {
    Long register(RegisterReqVO req);

    LoginRespVO login(LoginReqVO req);

    void logout();

    boolean status();

    UserRespDTO current();

    PermissionDTO info();

    List<MenuNodeDTO> tree();
}
