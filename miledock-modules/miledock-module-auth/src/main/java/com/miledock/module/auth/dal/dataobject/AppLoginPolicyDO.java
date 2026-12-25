package com.miledock.module.auth.dal.dataobject;

import com.miledock.framework.common.enums.CommonStatusEnum;
import com.miledock.module.auth.enums.LoginAuthType;

/**
 * 管理端读取的登录策略设置。
 *
 * @param code 应用内策略编码
 * @param name 策略名称
 * @param authType 认证方式
 * @param subjectSource 业务身份来源
 * @param subjectScope 业务身份命名空间
 * @param subjectType 业务身份类型
 * @param identityTypes 逗号分隔的登录标识类型
 * @param accessTokenTtl 访问令牌有效期
 * @param refreshTokenTtl 刷新会话有效期
 * @param status 启停状态
 */
public record AppLoginPolicyDO(String code, String name, LoginAuthType authType, String subjectSource,
                               String subjectScope, String subjectType, String identityTypes,
                               int accessTokenTtl, int refreshTokenTtl, CommonStatusEnum status) {}
