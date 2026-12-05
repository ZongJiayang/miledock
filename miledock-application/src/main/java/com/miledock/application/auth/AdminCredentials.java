package com.miledock.application.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** 校验部署时配置的管理员凭证，供登录入口建立会话。 */
@Service
public class AdminCredentials {
    private final String username;
    private final byte[] password;

    public AdminCredentials(@Value("${miledock.admin.username}") String username,
                           @Value("${miledock.admin.password}") String password) {
        if (username.isBlank() || password.isBlank()) {
            throw new IllegalArgumentException("管理员账号与密码不能为空");
        }
        this.username = username;
        this.password = password.getBytes(StandardCharsets.UTF_8);
    }

    public boolean matches(String suppliedName, String suppliedPassword) {
        boolean passwordMatches = MessageDigest.isEqual(password,
            suppliedPassword.getBytes(StandardCharsets.UTF_8));
        return passwordMatches && username.equals(suppliedName);
    }
}
