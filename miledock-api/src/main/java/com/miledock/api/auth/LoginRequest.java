package com.miledock.api.auth;

import jakarta.validation.constraints.NotBlank;

/** 用于建立管理员会话的登录凭证，与业务用户资料独立。 */
public record LoginRequest(@NotBlank String username, @NotBlank String password) {}
