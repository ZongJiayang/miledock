package com.miledock.module.auth.dal.dataobject;

import java.time.OffsetDateTime;

/**
 * 登录审计日志。
 *
 * @param accountId 统一账号主键，无法识别时为空
 * @param appId 认证接入应用主键
 * @param policyId 登录策略主键
 * @param accountSubjectId 本次登录使用的业务身份关联主键
 * @param identityType 登录标识类型
 * @param identityValue 脱敏后的登录标识值
 * @param authType 认证方式
 * @param result 登录结果：SUCCESS、FAILURE
 * @param reasonCode 失败原因码
 * @param reasonMessage 失败说明
 * @param clientIp 客户端地址
 * @param userAgent 客户端代理标识
 * @param traceId 请求追踪标识
 * @param occurredAt 发生时间
 */
public record LoginLogDO(Long accountId, Long appId, Long policyId, Long accountSubjectId,
                         String identityType, String identityValue, String authType,
                         String result, String reasonCode, String reasonMessage,
                         String clientIp, String userAgent, String traceId, OffsetDateTime occurredAt) {}
