package com.miledock.module.auth.dal.dataobject;

import java.time.OffsetDateTime;

/**
 * 登录会话落库记录。
 *
 * @param id 主键
 * @param accountId 统一账号主键
 * @param appId 认证接入应用主键
 * @param accountSubjectId 本次登录使用的业务身份关联主键
 * @param policyId 本次登录使用的策略主键
 * @param sessionId 会话唯一标识
 * @param status 会话状态：ACTIVE、REVOKED、EXPIRED
 * @param accountVersion 签发时账号会话版本
 * @param subjectVersion 签发时业务身份会话版本
 * @param appVersion 签发时应用会话版本
 * @param accessTokenExpireAt 访问令牌过期时间
 * @param refreshTokenExpireAt 刷新令牌过期时间
 * @param revokedAt 会话撤销时间
 * @param revokeReason 会话撤销原因
 */
public record AuthSessionDO(long id, long accountId, long appId, Long accountSubjectId, Long policyId,
                            String sessionId, String status, long accountVersion, Long subjectVersion,
                            long appVersion, OffsetDateTime accessTokenExpireAt, OffsetDateTime refreshTokenExpireAt,
                            OffsetDateTime revokedAt, String revokeReason) {}
