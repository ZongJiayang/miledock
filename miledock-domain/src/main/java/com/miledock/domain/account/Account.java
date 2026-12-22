package com.miledock.domain.account;

import com.miledock.types.exception.BusinessException;
import java.util.Locale;
import java.util.UUID;

/**
 * 轻应用平台账号。登录标识固定，个人资料只能修改展示名。
 * @param id 平台账号的 UUID 字符串，与业务资料和管理员标识独立
 * @param username 3 至 32 位小写字母、数字或下划线组成的唯一登录名
 * @param displayName 去除首尾空白的展示名，最多 64 个 Unicode 码点
 * @param status 当前账号是否允许建立和使用会话
 * @param sessionVersion 会话版本，从 1 开始，递增后旧会话失效
 */
public record Account(String id, String username, String displayName, Status status, long sessionVersion) {
    /** 平台账号的登录状态。 */
    public enum Status {
        /** 正常，可登录并使用平台功能。 */
        ACTIVE,
        /** 停用，拒绝新登录和已有会话。 */
        DISABLED
    }

    public Account {
        UUID.fromString(id);
        username = normalizeUsername(username);
        if (displayName == null || displayName.isBlank() || displayName.codePoints().anyMatch(Character::isISOControl)) {
            throw new BusinessException("INVALID_DISPLAY_NAME", "显示名不能为空或含有控制字符");
        }
        displayName = displayName.strip();
        if (displayName.codePointCount(0, displayName.length()) > 64) {
            throw new BusinessException("INVALID_DISPLAY_NAME", "显示名不能超过64个字符");
        }
        if (status == null || sessionVersion < 1) throw new IllegalArgumentException("账号状态或会话版本无效");
    }

    /** 限定本地口令登录名的字符集，避免大小写不同的同名账号。 */
    public static String normalizeUsername(String username) {
        if (username == null || !username.matches("[A-Za-z0-9_]{3,32}")) {
            throw new BusinessException("INVALID_USERNAME", "用户名应为3至32位字母、数字或下划线");
        }
        return username.toLowerCase(Locale.ROOT);
    }

    /** 密码保留原始空格，禁止截断或自动去掉首尾空白。 */
    public static Account register(String username, String password, String displayName) {
        int length = password == null ? 0 : password.codePointCount(0, password.length());
        if (length < 12 || length > 128 || password.isBlank()) {
            throw new BusinessException("INVALID_PASSWORD", "密码应为12至128个字符且不能全为空白");
        }
        return new Account(UUID.randomUUID().toString(), username, displayName, Status.ACTIVE, 1);
    }

    /** 修改展示名不改变登录身份，也不会使同一账号的其他设备退出。 */
    public Account rename(String name) {
        return new Account(id, username, name, status, sessionVersion);
    }

    /** 即使 Redis 中的会话尚未到期，也必须符合数据库当前的账号状态与版本。 */
    public boolean accepts(long version) {
        return status == Status.ACTIVE && sessionVersion == version;
    }
}
