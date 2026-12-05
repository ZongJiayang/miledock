package com.miledock.domain.identity.model;

import java.util.UUID;
import com.miledock.types.exception.BusinessException;

public final class User {
    private final UUID id;
    private final String username;
    private final String displayName;
    private UserStatus status;
    private final long version;

    private User(UUID id, String username, String displayName, UserStatus status, long version) {
        this.id = java.util.Objects.requireNonNull(id);
        if (username == null || !username.matches("[a-zA-Z0-9_]{3,32}"))
            throw new BusinessException("INVALID_USERNAME", "用户名应为3至32位字母、数字或下划线");
        if (displayName == null || displayName.isBlank() || displayName.length() > 64)
            throw new BusinessException("INVALID_DISPLAY_NAME", "显示名称应为1至64个字符");
        this.username = username;
        this.displayName = displayName;
        this.status = java.util.Objects.requireNonNull(status);
        this.version = version;
    }
    public static User create(String username, String displayName) {
        return new User(UUID.randomUUID(), username, displayName, UserStatus.ENABLED, 0);
    }
    public static User restore(UUID id, String username, String displayName, UserStatus status, long version) {
        return new User(id, username, displayName, status, version);
    }
    public boolean disable() {
        if (status == UserStatus.DISABLED) return false;
        status = UserStatus.DISABLED;
        return true;
    }
    public UUID id() { return id; }
    public String username() { return username; }
    public String displayName() { return displayName; }
    public UserStatus status() { return status; }
    public long version() { return version; }
}
