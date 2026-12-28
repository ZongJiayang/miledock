package com.miledock.module.auth.dal.dataobject;

import com.miledock.framework.common.enums.CommonStatusEnum;
import com.miledock.module.auth.enums.LoginAuthType;
import com.miledock.module.auth.enums.LoginIdentityType;

/**
 * 应用允许执行的登录策略。
 *
 * @param id 策略主键
 * @param authType 认证方式
 * @param identityType 允许使用的登录标识类型
 * @param policyVersion 策略版本
 * @param accessTokenTtl 访问令牌有效期，单位秒
 * @param refreshTokenTtl 刷新会话总有效期，单位秒
 * @param configurable 是否允许应用管理员调整
 * @param requirePerm 是否要求接入权限系统校验
 * @param callbackUrl 业务准入校验回调地址
 * @param callbackOnRefresh 刷新令牌时是否重新执行业务回调
 * @param captchaRequired 是否要求图形验证码
 * @param maxLoginFailures 连续认证失败次数阈值
 * @param lockSeconds 达到失败阈值后的锁定时长，单位秒
 * @param status 启停状态
 */
public record LoginPolicyDO(long id, LoginAuthType authType, LoginIdentityType identityType,
                            long policyVersion, int accessTokenTtl, int refreshTokenTtl,
                            boolean configurable, boolean requirePerm, String callbackUrl,
                            boolean callbackOnRefresh, boolean captchaRequired,
                            int maxLoginFailures, int lockSeconds, CommonStatusEnum status) {}
