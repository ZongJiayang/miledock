package com.miledock.module.auth.dal.redis;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Repository;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.List;

/** 保存短生命周期的登录挑战，成功核验时原子消费。 */
@Repository
@RequiredArgsConstructor
public class LoginChallengeDAO {
    public static final Duration TTL = Duration.ofMinutes(5);
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String PREFIX = "miledock:auth:challenge:";
    private static final DefaultRedisScript<Long> VERIFY_CODE = new DefaultRedisScript<>("""
            local record = redis.call('GET', KEYS[1])
            if not record then return 0 end
            local separator = string.find(record, ':', 1, true)
            local digest = string.sub(record, 1, separator - 1)
            local remaining = tonumber(string.sub(record, separator + 1)) - 1
            if digest == ARGV[1] then
                redis.call('DEL', KEYS[1])
                return 1
            end
            if remaining <= 0 then
                redis.call('DEL', KEYS[1])
            else
                redis.call('SET', KEYS[1], digest .. ':' .. remaining, 'KEEPTTL')
            end
            return 0
            """, Long.class);

    private final StringRedisTemplate redis;

    /** 产生适合在客户端传输的随机挑战值。 */
    public static String randomValue() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** 保留验证码摘要及最多五次尝试的额度。 */
    public void saveCode(String scope, String id, String digest) {
        redis.opsForValue().set(PREFIX + scope + ":otp:" + id, digest + ":5", TTL);
    }

    /** 消费正确验证码，错误尝试扣减额度并保留原来的到期时间。 */
    public boolean consumeCode(String scope, String id, String digest) {
        return Long.valueOf(1).equals(redis.execute(VERIFY_CODE, List.of(PREFIX + scope + ":otp:" + id), digest));
    }

    /** 将授权状态及浏览器持有的独立挑战标识绑定到同一条记录。 */
    public void saveAuthorization(String scope, String id, String state, String verifier) {
        redis.opsForValue().set(authorizationKey(scope, id, state), verifier, TTL);
    }

    /** 匹配客户端挑战与回传状态后，一次性取出换票所需的校验值。 */
    public String consumeAuthorization(String scope, String id, String state) {
        return redis.opsForValue().getAndDelete(authorizationKey(scope, id, state));
    }

    private String authorizationKey(String scope, String id, String state) {
        return PREFIX + scope + ":oauth:" + id + ":" + state;
    }
}
