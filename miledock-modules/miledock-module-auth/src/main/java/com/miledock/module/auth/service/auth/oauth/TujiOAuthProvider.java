package com.miledock.module.auth.service.auth.oauth;

import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_403;
import static com.miledock.framework.common.util.ServiceExceptionUtil.exception;

import com.miledock.module.auth.enums.LoginAuthType;
import com.miledock.module.auth.framework.LoginChannelHttp;
import com.miledock.module.auth.framework.LoginChannelProperties;
import com.miledock.module.auth.framework.LoginChannelProperties.Provider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

/** 按兔迹换票契约认证授权码，只使用成功响应中的稳定 userId。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TujiOAuthProvider implements OAuthProvider {
    private final LoginChannelHttp http;
    private final LoginChannelProperties properties;

    @Override
    public LoginAuthType authType() {
        return LoginAuthType.TUJI;
    }

    @Override
    public String identityScope() {
        Provider config = properties.getTuji();
        String scope = OAuthProviderSettings.identityScope(authType(), config);
        LoginChannelHttp.httpsUri(config.getTokenUrl());
        return scope;
    }

    @Override
    public String authorizationUrl(String state, String verifier) {
        Provider config = properties.getTuji();
        String template = config.getAuthorizationUrl();
        if (template == null || !template.contains("{state}") || !template.contains("{redirectUri}")) {
            throw exception(HTTP_403);
        }
        String url = UriComponentsBuilder.fromUriString(template).encode().buildAndExpand(Map.of(
                "clientId", config.getClientId(), "redirectUri", config.getRedirectUri(), "state", state)).toUriString();
        return LoginChannelHttp.httpsUri(url).toString();
    }

    @Override
    public String verifyCode(String code, String state, String verifier) {
        Provider config = properties.getTuji();
        String credentials = config.getClientId() + " " + config.getClientSecret();
        // 兔迹使用 Base64 封装客户端凭据，传输与回调地址均由服务端配置。
        String clientAuthn = Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8));
        try {
            JsonNode reply = http.client().post().uri(LoginChannelHttp.httpsUri(config.getTokenUrl()))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("clientAuthn", clientAuthn, "code", code, "state", state,
                            "redirectUri", config.getRedirectUri(), "grantType", "authorization_code", "extraUserInfo", true))
                    .retrieve().body(JsonNode.class);
            if (reply == null || !reply.path("succ").isBoolean() || !reply.path("succ").asBoolean()) {
                return null;
            }
            JsonNode data = reply.hasNonNull("data") ? reply.path("data") : reply;
            JsonNode userId = data.path("outerUser").path("userId");
            return userId.isTextual() || userId.isIntegralNumber() ? userId.asString() : null;
        } catch (RestClientException ex) {
            log.warn("兔迹授权校验请求失败");
            return null;
        }
    }
}
