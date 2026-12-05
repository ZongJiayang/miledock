package com.miledock.api.identity;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 创建业务用户的请求体，在 HTTP 入口校验用户名格式与显示名称长度。 */
public record CreateUserRequest(
    @NotBlank @Pattern(regexp = "[a-zA-Z0-9_]{3,32}") String username,
    @NotBlank @Size(max = 64) String displayName) {}
