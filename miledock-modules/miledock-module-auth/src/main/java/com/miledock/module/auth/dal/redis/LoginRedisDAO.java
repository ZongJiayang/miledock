package com.miledock.module.auth.dal.redis;

import lombok.RequiredArgsConstructor;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.util.List;

/** 原子预占登录尝试次数，首次请求设置十五分钟窗口。 */
@Component
@RequiredArgsConstructor
public class LoginRedisDAO {
    private final StringRedisTemplate redis;
    private static final DefaultRedisScript<Long> ATTEMPT =
            new DefaultRedisScript<>(
                    "local n=redis.call('incr',KEYS[1]); if n==1 then"
                            + " redis.call('expire',KEYS[1],900) end; return n",
                    Long.class);

    private String key(String account) {
        return "miledock:auth:login-fail:" + account;
    }

    public boolean allowed(String account) {
        return redis.execute(ATTEMPT, List.of(key(account))) <= 5;
    }

    public void clear(String account) {
        redis.delete(key(account));
    }
}
