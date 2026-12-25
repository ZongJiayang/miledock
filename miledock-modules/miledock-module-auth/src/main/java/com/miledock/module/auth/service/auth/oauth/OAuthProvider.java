package com.miledock.module.auth.service.auth.oauth;

import com.miledock.module.auth.enums.LoginAuthType;

/** 第三方授权及换票适配器，只返回提供方确认的稳定身份。 */
public interface OAuthProvider {
    /** 返回该提供方对应的认证类型。 */
    LoginAuthType authType();

    /** 返回包含客户端 ID 的标识命名空间，配置不可用时拒绝调用。 */
    String identityScope();

    /** 创建绑定回调状态的第三方授权地址。 */
    String authorizationUrl(String state, String verifier);

    /** 校验授权码并获取提供方稳定主键，失败时返回空。 */
    String verifyCode(String code, String state, String verifier);
}
