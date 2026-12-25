package com.miledock.module.auth.service.auth.oauth;

import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_403;
import static com.miledock.framework.common.util.ServiceExceptionUtil.exception;

import com.miledock.module.auth.enums.LoginAuthType;
import com.miledock.module.auth.framework.LoginChannelHttp;
import com.miledock.module.auth.framework.LoginChannelProperties.Provider;

/** 校验服务端渠道设置并生成绑定标识使用的命名空间。 */
final class OAuthProviderSettings {
    private OAuthProviderSettings() {}

    /** 按提供方及应用隔离外部主体标识。 */
    static String identityScope(LoginAuthType type, Provider provider) {
        String clientId = provider.getClientId();
        String secret = provider.getClientSecret();
        if (clientId == null || !clientId.matches("[A-Za-z0-9_.-]{1,59}")
                || secret == null || secret.isBlank()) {
            throw exception(HTTP_403);
        }
        LoginChannelHttp.httpsUri(provider.getRedirectUri());
        return type.name() + ":" + clientId;
    }
}
