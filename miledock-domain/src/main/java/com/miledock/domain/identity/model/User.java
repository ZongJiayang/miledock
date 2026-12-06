package com.miledock.domain.identity.model;

import java.util.UUID;
import com.miledock.types.exception.BusinessException;

/** 业务用户实体，在创建和从存储重建时均校验用户名与显示名称。 */
public final class User {
    /** 创建资料时生成的唯一标识，持久化重建时保留原值。 */
    private final UUID id;
    /** 唯一业务用户名，由 3 至 32 位英文字母、数字或下划线组成。 */
    private final String username;
    /** 对外展示的名称，不能为空白，长度最多为 64 个 UTF-16 代码单元。 */
    private final String displayName;
    /** 资料的当前状态，新建时启用，禁用操作将其置为 DISABLED。 */
    private UserStatus status;
    /** 本次加载的乐观锁版本，新建时为 0，保存时用于检测并发修改。 */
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
    /** 保留已有标识、状态与版本，以便后续写入时检测并发修改。 */
    public static User restore(UUID id, String username, String displayName, UserStatus status, long version) {
        return new User(id, username, displayName, status, version);
    }
    /** 首次禁用返回 true；已禁用返回 false，调用方据此跳过写库。 */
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
