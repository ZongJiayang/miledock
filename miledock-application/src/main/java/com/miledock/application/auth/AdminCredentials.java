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

    /**
     * 载入管理员凭证，启动时拒绝空白配置。
     * @param username 部署时配置的管理员登录名
     * @param password 部署时配置的管理员密码
     * @throws IllegalArgumentException 登录名或密码为空白
     */
    public AdminCredentials(@Value("${miledock.admin.username}") String username,
                           @Value("${miledock.admin.password}") String password) {
        if (username.isBlank() || password.isBlank()) {
            throw new IllegalArgumentException("管理员账号与密码不能为空");
        }
        this.username = username;
        this.password = password.getBytes(StandardCharsets.UTF_8);
    }

    /**
     * 校验登录请求提供的凭证，供调用方决定是否签发会话令牌。
     * @param suppliedName 请求提交的管理员登录名
     * @param suppliedPassword 请求提交的密码
     * @return 登录名和密码均匹配时为 true
     */
    public boolean matches(String suppliedName, String suppliedPassword) {
        boolean passwordMatches = MessageDigest.isEqual(password,
            suppliedPassword.getBytes(StandardCharsets.UTF_8));
        return passwordMatches && username.equals(suppliedName);
    }
}
