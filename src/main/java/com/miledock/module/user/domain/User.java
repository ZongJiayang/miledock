package com.miledock.module.user.domain;

import com.miledock.common.exception.BusinessException;
import com.miledock.common.exception.ErrorCode;
import java.util.UUID;

public record User(UUID id, String username, String displayName, UserStatus status) {
    public static User create(String username, String displayName) {
        if (username == null || !username.matches("[a-zA-Z0-9_]{1,32}")) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "用户名应为 1 到 32 位字母、数字或下划线");
        }
        if (displayName == null || displayName.isBlank() || displayName.length() > 64) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "显示名称不能为空且最多 64 个字符");
        }
        return new User(UUID.randomUUID(), username, displayName.strip(), UserStatus.ENABLED);
    }
}
