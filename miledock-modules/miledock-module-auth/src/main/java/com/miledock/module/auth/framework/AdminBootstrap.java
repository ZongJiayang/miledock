package com.miledock.module.auth.framework;

import com.miledock.module.system.api.permission.PermissionApi;
import com.miledock.module.user.api.user.dto.UserCreateReqDTO;

import lombok.RequiredArgsConstructor;

import org.springframework.boot.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/** 仅在配置初始密码时执行一次超级管理员引导。 */
@Component
@ConditionalOnProperty(name = "miledock.bootstrap.password")
@RequiredArgsConstructor
public class AdminBootstrap implements ApplicationRunner {
    private final PermissionApi permissions;
    private final Environment env;

    public void run(ApplicationArguments args) {
        String password = env.getProperty("miledock.bootstrap.password", "");
        if (password.isEmpty()) return;
        String name = env.getProperty("miledock.bootstrap.username", "root");
        if (!name.matches("[a-zA-Z0-9_.-]{3,64}")
                || password.isBlank()
                || password.length() < 12
                || password.length() > 128) throw new IllegalArgumentException("初始管理员账号或密码长度无效");
        permissions.bootstrap(new UserCreateReqDTO(name, password, "超级管理员"));
    }
}
