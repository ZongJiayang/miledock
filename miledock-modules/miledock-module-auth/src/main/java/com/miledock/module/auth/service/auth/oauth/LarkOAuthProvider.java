package com.miledock.module.auth.service.auth.oauth;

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
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.Map;

/** 使用飞书官方授权码接口和用户信息接口核验应用范围内的 open_id。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LarkOAuthProvider implements OAuthProvider {
    private static final String AUTHORIZE = "https://accounts.feishu.cn/open-apis/authen/v1/authorize";
    private static final String TOKEN = "https://open.feishu.cn/open-apis/authen/v2/oauth/token";
    private static final String USER_INFO = "https://open.feishu.cn/open-apis/authen/v1/user_info";
    private final LoginChannelHttp http;
    private final LoginChannelProperties properties;

    @Override
    public LoginAuthType authType() {
        return LoginAuthType.LARK;
    }

    @Override
    public String identityScope() {
        return OAuthProviderSettings.identityScope(authType(), properties.getLark());
    }

    @Override
    public String authorizationUrl(String state, String verifier) {
        Provider config = properties.getLark();
        return UriComponentsBuilder.fromUriString(AUTHORIZE)
                .queryParam("client_id", "{clientId}")
                .queryParam("redirect_uri", "{redirect}")
                .queryParam("response_type", "code")
                .queryParam("state", "{state}")
                .queryParam("code_challenge", "{challenge}")
                .queryParam("code_challenge_method", "S256")
                .encode().buildAndExpand(Map.of("clientId", config.getClientId(),
                        "redirect", config.getRedirectUri(), "state", state, "challenge", challenge(verifier)))
                .toUriString();
    }

    @Override
    public String verifyCode(String code, String state, String verifier) {
        Provider config = properties.getLark();
        try {
            JsonNode token = http.client().post().uri(TOKEN).contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("grant_type", "authorization_code", "client_id", config.getClientId(),
                            "client_secret", config.getClientSecret(), "code", code,
                            "redirect_uri", config.getRedirectUri(), "code_verifier", verifier))
                    .retrieve().body(JsonNode.class);
            if (!success(token) || !token.path("access_token").isTextual()
                    || token.path("access_token").asString().isBlank()) {
                return null;
            }

            // 使用飞书返回的用户令牌查询身份，客户端提交的用户资料不参与账号匹配。
            JsonNode user = http.client().get().uri(USER_INFO)
                    .headers(headers -> headers.setBearerAuth(token.path("access_token").asString()))
                    .retrieve().body(JsonNode.class);
            if (!success(user)) {
                return null;
            }
            JsonNode openId = user.path("data").path("open_id");
            return openId.isTextual() ? openId.asString() : null;
        } catch (RestClientException ex) {
            log.warn("飞书授权校验请求失败");
            return null;
        }
    }

    private boolean success(JsonNode response) {
        return response != null && response.path("code").isIntegralNumber() && response.path("code").asInt() == 0;
    }

    private String challenge(String verifier) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("无法生成飞书 PKCE 校验值", ex);
        }
    }
}
