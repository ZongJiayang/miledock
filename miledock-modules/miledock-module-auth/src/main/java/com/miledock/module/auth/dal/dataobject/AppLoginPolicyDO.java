package com.miledock.module.auth.dal.dataobject;

import com.miledock.framework.common.enums.CommonStatusEnum;
import com.miledock.module.auth.enums.LoginAuthType;
import com.miledock.module.auth.enums.LoginIdentityType;

/**
 * 管理端读取的登录策略设置。
 *
 * @param code 应用内策略编码
 * @param name 策略名称
 * @param authType 认证方式
 * @param identityType 允许使用的登录标识类型
 * @param configurable 是否允许应用管理员调整
 * @param accessTokenTtl 访问令牌有效期
 * @param refreshTokenTtl 刷新会话有效期
 * @param status 启停状态
 */
public record AppLoginPolicyDO(String code, String name, LoginAuthType authType, LoginIdentityType identityType,
                               boolean configurable, int accessTokenTtl, int refreshTokenTtl,
                               CommonStatusEnum status) {}
