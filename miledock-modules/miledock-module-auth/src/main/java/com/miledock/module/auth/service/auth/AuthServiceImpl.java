package com.miledock.module.auth.service.auth;

import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.*;
import static com.miledock.framework.common.util.ServiceExceptionUtil.*;
import static com.miledock.module.auth.enums.ErrorCodeConstants.*;

import cn.dev33.satoken.stp.StpUtil;

import com.miledock.framework.satoken.context.LoginContext;
import com.miledock.module.auth.controller.client.auth.vo.LoginReqVO;
import com.miledock.module.auth.controller.client.auth.vo.LoginRespVO;
import com.miledock.module.auth.controller.client.auth.vo.RegisterReqVO;
import com.miledock.module.auth.dal.redis.LoginRedisDAO;
import com.miledock.module.auth.service.loginlog.LoginLogService;
import com.miledock.module.system.api.permission.PermissionApi;
import com.miledock.module.system.api.permission.dto.MenuNodeDTO;
import com.miledock.module.system.api.permission.dto.PermissionDTO;
import com.miledock.module.user.api.user.UserApi;
import com.miledock.module.user.api.user.dto.UserCreateReqDTO;
import com.miledock.module.user.api.user.dto.UserRespDTO;

import jakarta.servlet.http.HttpServletRequest;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** 认证与登录会话实现。 */
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {
    private final UserApi users;
    private final PermissionApi permissions;
    private final LoginRedisDAO attempts;
    private final LoginLogService logs;
    private final HttpServletRequest request;
    private final LoginContext context;

    /** 注册身份和普通角色共用一个数据库事务。 */
    @Transactional
    @Override
    public Long register(RegisterReqVO req) {
        Long uid =
                users.register(
                        new UserCreateReqDTO(req.username(), req.password(), req.nickname()));
        permissions.bindDefault(uid);
        return uid;
    }

    /** 不向调用者区分账号不存在、密码错误和账号停用。 */
    @Transactional
    @Override
    public LoginRespVO login(LoginReqVO req) {
        String name = req.username();
        if (!attempts.allowed(name)) {
            logs.record(null, name, "超过限制", request);
            throw exception(LIMIT);
        }
        Long id = users.authenticate(name, req.password(), request.getRemoteAddr());
        if (id == null) {
            logs.record(null, name, "认证失败", request);
            throw exception(INVALID);
        }
        attempts.clear(name);
        StpUtil.login(id);
        logs.record(id, name, null, request);
        return new LoginRespVO(StpUtil.getTokenValue(), StpUtil.getTokenTimeout());
    }

    @Override
    public void logout() {
        StpUtil.logout();
    }

    @Override
    public boolean status() {
        return StpUtil.isLogin();
    }

    @Override
    public UserRespDTO current() {
        return users.getUser(context.requiredId());
    }

    @Override
    public PermissionDTO info() {
        return permissions.info(context.requiredId());
    }

    @Override
    public List<MenuNodeDTO> tree() {
        return permissions.tree(context.requiredId());
    }
}
