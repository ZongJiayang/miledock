package com.miledock.module.auth.dal.redis;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Locale;

/** 原子限制同一连接来源及同一来源账号的登录尝试次数。 */
@Repository
@RequiredArgsConstructor
public class LoginAttemptDAO {
    private static final int WINDOW_SECONDS = 900;
    private static final int SOURCE_LIMIT = 60;
    private static final int SOURCE_ACCOUNT_LIMIT = 5;
    private static final String KEY_PREFIX = "miledock:auth:login:";
    private static final DefaultRedisScript<Long> ATTEMPT = new DefaultRedisScript<>("""
            local count = redis.call('INCR', KEYS[1])
            if count == 1 then redis.call('EXPIRE', KEYS[1], ARGV[1]) end
            return count
            """, Long.class);

    private final StringRedisTemplate redis;

    /** 为当前尝试预占来源及来源账号的额度。 */
    public boolean reserve(String sourceAddress, String identifier) {
        String source = KEY_PREFIX + sourceAddress;
        return belowLimit(source, SOURCE_LIMIT)
                && (identifier == null
                    || belowLimit(source + ":" + identifier.toLowerCase(Locale.ROOT), SOURCE_ACCOUNT_LIMIT));
    }

    /** 限制来源和目标的挑战创建次数，防止重复投递验证码。 */
    public boolean reserveChallenge(String sourceAddress, String identifier) {
        String prefix = KEY_PREFIX + "challenge:";
        return belowLimit(prefix + "source:" + sourceAddress, 20)
                && (identifier == null || belowLimit(prefix + "target:" + identifier.toLowerCase(Locale.ROOT), 3));
    }

    /** 限制同一来源与目标用户名的注册尝试，防止批量开户与用户名枚举。 */
    public boolean reserveRegister(String sourceAddress, String identifier) {
        String prefix = KEY_PREFIX + "register:";
        return belowLimit(prefix + "source:" + sourceAddress, 20)
                && (identifier == null || belowLimit(prefix + "target:" + identifier.toLowerCase(Locale.ROOT), 3));
    }

    /** 限制同一来源的续签请求，独立于登录和验证码额度。 */
    public boolean reserveRefresh(String sourceAddress) {
        return belowLimit(KEY_PREFIX + "refresh:" + sourceAddress, SOURCE_LIMIT);
    }

    private boolean belowLimit(String key, int limit) {
        Long count = redis.execute(ATTEMPT, List.of(key), Integer.toString(WINDOW_SECONDS));
        return count != null && count <= limit;
    }
}
