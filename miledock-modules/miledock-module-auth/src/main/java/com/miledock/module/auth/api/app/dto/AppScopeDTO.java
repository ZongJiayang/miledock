package com.miledock.module.auth.api.app.dto;

/**
 * 应用会话所需的应用范围。
 *
 * @param id 应用主键
 * @param appCode 应用编码
 * @param subjectSource 业务身份来源
 * @param subjectScope 业务身份命名空间
 * @param subjectType 业务身份类型
 * @param sessionVersion 应用会话版本，签发与校验会话时须与令牌携带版本一致
 */
public record AppScopeDTO(long id, String appCode, String subjectSource, String subjectScope, String subjectType,
                          long sessionVersion) {}
