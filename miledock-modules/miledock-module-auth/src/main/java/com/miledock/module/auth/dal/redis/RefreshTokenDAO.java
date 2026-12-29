package com.miledock.module.auth.dal.redis;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;

/** 保存刷新会话状态，按应用隔离并原子消费一次性令牌。 */
@Repository
@RequiredArgsConstructor
public class RefreshTokenDAO {
    private static final String PREFIX = "miledock:auth:refresh:";
    private final StringRedisTemplate redis;
    private final JsonMapper json;

    /** 签发刷新令牌，Redis 只保留令牌摘要。 */
    public String issue(long appId, State state, long seconds) {
        String token = LoginChallengeDAO.randomValue();
        redis.opsForValue().set(key(appId, token), json.writeValueAsString(state), Duration.ofSeconds(seconds));
        return token;
    }

    /** 同一刷新令牌即使被并发提交也只能消费一次。 */
    public State consume(long appId, String token) {
        String value = redis.opsForValue().getAndDelete(key(appId, token));
        return value == null ? null : json.readValue(value, State.class);
    }

    private String key(long appId, String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII));
            return PREFIX + appId + ":" + HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("无法初始化刷新令牌摘要", ex);
        }
    }

    /**
     * 刷新时重新校验的身份和会话版本。
     *
     * @param policyId 登录策略主键
     * @param policyVersion 登录策略版本
     * @param accountId 账号主键
     * @param accountSubjectId 账号身份关联主键
     * @param accountVersion 账号会话版本
     * @param subjectVersion 身份会话版本
     * @param appVersion 签发时应用会话版本，应用停用后版本递增，旧刷新状态失效
     * @param issuedAt 首次签发时间，纪元秒
     * @param expiresAt 刷新会话截止时间，纪元秒
     */
    public record State(long policyId, long policyVersion, long accountId, long accountSubjectId,
                        long accountVersion, long subjectVersion, long appVersion, long issuedAt, long expiresAt) {}
}
