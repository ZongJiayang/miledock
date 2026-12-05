package com.miledock.trigger.http;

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

    public AuthController(AdminCredentials credentials) {
        this.credentials = credentials;
    }

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        if (!credentials.matches(request.username(), request.password())) {
            throw new BusinessException("INVALID_CREDENTIALS", "账号或密码错误");
        }
        // 配置的登录名可以更换；角色映射使用固定的内部身份 admin。
        StpUtil.login("admin");
        return new LoginResponse(StpUtil.getTokenValue());
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout() {
        StpUtil.logout();
    }
}
