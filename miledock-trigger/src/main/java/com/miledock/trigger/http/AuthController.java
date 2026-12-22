package com.miledock.trigger.http;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.stp.StpUtil;
import com.miledock.api.auth.LoginRequest;
import com.miledock.api.auth.LoginResponse;
import com.miledock.application.auth.AdminCredentials;
import com.miledock.types.exception.BusinessException;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/** 管理配置管理员的登录和退出，会话身份独立于业务用户 UUID。 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final AdminCredentials credentials;

    /**
     * 为登录入口提供部署时配置的凭证校验服务。
     * @param credentials 管理员凭证校验服务
     */
    public AuthController(AdminCredentials credentials) {
        this.credentials = credentials;
    }

    /**
     * 核验管理员凭证并建立会话，供客户端访问受保护接口。账号或密码错误时返回 401。
     * @param request 请求体中的管理员登录名和密码
     * @return HTTP 200，响应体包含后续请求使用的令牌
     */
    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        if (!credentials.matches(request.username(), request.password())) {
            throw new BusinessException("INVALID_CREDENTIALS", "账号或密码错误");
        }
        // 配置的登录名可以更换；角色映射使用固定的内部身份 admin。
        StpUtil.login("admin");
        return new LoginResponse(StpUtil.getTokenValue());
    }

    /**
     * 注销请求头 miledock-token 对应的会话，使该令牌失效。接口无需请求体，成功返回 HTTP 204，无响应体。
     */
    @SaCheckLogin
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout() {
        StpUtil.logout();
    }
}
