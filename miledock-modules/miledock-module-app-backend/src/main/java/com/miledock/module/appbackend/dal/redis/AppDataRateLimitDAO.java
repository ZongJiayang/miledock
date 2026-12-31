package com.miledock.module.appbackend.dal.redis;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Repository;

import java.util.List;

/** 基于 Redis 原子计数限制用户、应用与接口维度的调用频率，窗口过期后自动恢复额度。 */
@Repository
@RequiredArgsConstructor
public class AppDataRateLimitDAO {
    private static final int WINDOW_SECONDS = 60;
    /** 单用户单接口每分钟最多 120 次调用。 */
    private static final int USER_ENDPOINT_LIMIT = 120;
    /** 单应用每分钟最多 600 次调用。 */
    private static final int APP_LIMIT = 600;
    private static final String KEY_PREFIX = "miledock:appdata:invoke:";
    private static final DefaultRedisScript<Long> ATTEMPT = new DefaultRedisScript<>("""
            local count = redis.call('INCR', KEYS[1])
            if count == 1 then redis.call('EXPIRE', KEYS[1], ARGV[1]) end
            return count
            """, Long.class);

    private final StringRedisTemplate redis;

    /** 同时占用用户接口与应用的调用额度，任一超限即拒绝。 */
    public boolean reserve(long ownerId, long appId, String endpointCode) {
        boolean userAllowed = belowLimit(
                KEY_PREFIX + "user:" + ownerId + ":" + appId + ":" + endpointCode, USER_ENDPOINT_LIMIT);
        boolean appAllowed = belowLimit(KEY_PREFIX + "app:" + appId, APP_LIMIT);
        return userAllowed && appAllowed;
    }

    private boolean belowLimit(String key, int limit) {
        Long count = redis.execute(ATTEMPT, List.of(key), Integer.toString(WINDOW_SECONDS));
        return count != null && count <= limit;
    }
}
