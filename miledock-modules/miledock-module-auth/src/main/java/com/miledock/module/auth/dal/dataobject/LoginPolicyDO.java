package com.miledock.module.auth.dal.dataobject;

/**
 * 应用允许执行的登录策略。
 *
 * @param id 策略主键
 * @param authType 认证方式
 * @param subjectSource 业务身份来源
 * @param subjectScope 业务命名空间
 * @param subjectType 业务身份类型
 * @param accessTokenTtl 访问令牌有效期，单位秒
 * @param refreshTokenTtl 刷新会话总有效期，单位秒
 */
public record LoginPolicyDO(long id, String authType, String subjectSource, String subjectScope,
                            String subjectType, int accessTokenTtl, int refreshTokenTtl) {}
