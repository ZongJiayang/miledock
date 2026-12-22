package com.miledock.infrastructure.account;

import com.miledock.domain.account.Account;
import com.miledock.domain.account.AccountSessions;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Optional;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/** 每次登录生成独立的随机凭证。Redis 仅以令牌摘要寻址，与 Sa-Token 的键空间分离。 */
@Component
public class RedisAccountSessions implements AccountSessions {
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
    private final SecureRandom random = new SecureRandom();
    private final StringRedisTemplate redis;

    public RedisAccountSessions(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public Ticket issue(Account account) {
        Ticket ticket = new Ticket(randomValue(), randomValue());
        // 三个字段仅含 UUID、正整数和 Base64URL，分隔符不会与字段内容冲突。
        String value = account.id() + ":" + account.sessionVersion() + ":" + ticket.csrfToken();
        redis.opsForValue().set(key(ticket.token()), value, LIFETIME);
        return ticket;
    }

    @Override
    public Optional<Session> find(String token) {
        if (token == null || !token.matches("[a-zA-Z0-9_-]{43}")) return Optional.empty();
        String value = redis.opsForValue().get(key(token));
        if (value == null) return Optional.empty();
        String[] fields = value.split(":", 3);
        return Optional.of(new Session(fields[0], Long.parseLong(fields[1]), fields[2]));
    }

    @Override
    public void revoke(String token) {
        redis.delete(key(token));
    }

    private String randomValue() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return ENCODER.encodeToString(bytes);
    }

    private static String key(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII));
            return "miledock:platform:session:" + ENCODER.encodeToString(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("当前运行环境缺少 SHA-256", e);
        }
    }
}
