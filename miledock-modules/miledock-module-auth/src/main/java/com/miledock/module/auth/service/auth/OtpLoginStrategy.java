package com.miledock.module.auth.service.auth;

import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_400;
import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_403;
import static com.miledock.framework.common.util.ServiceExceptionUtil.exception;
import static com.miledock.module.auth.dal.redis.LoginChallengeDAO.TTL;
import static com.miledock.module.auth.service.account.LoginIdentityService.DEFAULT_SCOPE;

import com.miledock.module.auth.api.app.dto.AppScopeDTO;
import com.miledock.module.auth.controller.client.auth.vo.*;
import com.miledock.module.auth.dal.dataobject.LoginPolicyDO;
import com.miledock.module.auth.dal.redis.LoginChallengeDAO;
import com.miledock.module.auth.enums.LoginAuthType;
import com.miledock.module.auth.enums.LoginIdentityType;
import com.miledock.module.auth.framework.LoginChannelHttp;
import com.miledock.module.auth.framework.LoginChannelProperties;
import com.miledock.module.auth.service.account.AuthenticatedSubject;
import com.miledock.module.auth.service.account.LoginIdentityService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Locale;
import java.util.Map;

/** 使用短信或邮件收到的一次性验证码核验已绑定身份。 */
@Slf4j
@Component
public class OtpLoginStrategy extends AbstractLoginStrategy {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final LoginIdentityService identities;
    private final LoginChallengeDAO challenges;
    private final LoginChannelHttp http;
    private final LoginChannelProperties properties;

    public OtpLoginStrategy(AppSessionService sessions, LoginIdentityService identities,
                            LoginChallengeDAO challenges, LoginChannelHttp http, LoginChannelProperties properties) {
        super(sessions);
        this.identities = identities;
        this.challenges = challenges;
        this.http = http;
        this.properties = properties;
    }

    @Override
    public LoginAuthType authType() {
        return LoginAuthType.OTP;
    }

    @Override
    public LoginChallengeRespVO prepare(AppScopeDTO app, LoginPolicyDO policy, LoginChallengeReqVO request) {
        LoginIdentityType type = request.getIdentityType();
        String identifier = recipient(type, request.getIdentifier());
        identities.requireAllowed(policy, type);
        LoginChannelProperties.Otp config = requireConfiguration();
        URI delivery = LoginChannelHttp.httpsUri(config.getDeliveryUrl());
        String id = LoginChallengeDAO.randomValue();

        // 对未绑定或身份不唯一的收件标识返回相同的挑战响应，不投递验证码。
        AuthenticatedSubject subject = identities.resolve(policy, type, DEFAULT_SCOPE, identifier);
        if (subject != null) {
            String code = String.format(Locale.ROOT, "%06d", RANDOM.nextInt(1_000_000));
            try {
                ResponseEntity<Void> response = http.client().post().uri(delivery)
                        .headers(headers -> headers.setBearerAuth(config.getDeliveryToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of("type", type.name(), "recipient", identifier, "code", code, "expiresIn", TTL.toSeconds()))
                        .retrieve().toBodilessEntity();
                if (response.getStatusCode().is2xxSuccessful()) {
                    challenges.saveCode(scope(app, policy, subject), id, digest(config, id, type, identifier, code));
                }
            } catch (RestClientException ex) {
                // 投递失败不返回供应商明细或收件标识，也不保留可核验的挑战。
                log.warn("验证码投递服务调用失败，应用编号 {}", app.id());
            }
        }
        return new LoginChallengeRespVO(id, TTL.toSeconds(), null, null);
    }

    @Override
    protected void validate(LoginReqVO request) {
        recipient(request.getIdentityType(), request.getIdentifier());
        if (request.getChallengeId() == null || request.getVerificationCode() == null || request.getUsername() != null) {
            throw exception(HTTP_400);
        }
    }

    @Override
    protected AuthenticatedSubject authenticate(AppScopeDTO app, LoginPolicyDO policy, LoginReqVO request) {
        LoginIdentityType type = request.getIdentityType();
        identities.requireAllowed(policy, type);
        String identifier = type.normalize(request.getIdentifier());
        AuthenticatedSubject subject = identities.resolve(policy, type, DEFAULT_SCOPE, identifier);
        if (subject == null) {
            return null;
        }
        String digest = digest(requireConfiguration(), request.getChallengeId(), type, identifier, request.getVerificationCode());
        if (!challenges.consumeCode(scope(app, policy, subject), request.getChallengeId(), digest)) {
            return null;
        }
        return subject;
    }

    private String recipient(LoginIdentityType type, String value) {
        String normalized = type == null || !type.supportsCode() ? null : type.normalize(value);
        if (normalized == null) {
            throw exception(HTTP_400);
        }
        return normalized;
    }

    private LoginChannelProperties.Otp requireConfiguration() {
        LoginChannelProperties.Otp config = properties.getOtp();
        if (config.getDigestKey() == null || config.getDigestKey().length() < 32
                || config.getDeliveryToken() == null || config.getDeliveryToken().isBlank()
                || config.getDeliveryUrl() == null || config.getDeliveryUrl().isBlank()) {
            throw exception(HTTP_403);
        }
        return config;
    }

    private String digest(LoginChannelProperties.Otp config, String id, LoginIdentityType type,
                          String identifier, String code) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(config.getDigestKey().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] bytes = mac.doFinal((id + "|" + type + "|" + identifier + "|" + code).getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("无法初始化验证码摘要", ex);
        }
    }

    private String scope(AppScopeDTO app, LoginPolicyDO policy, AuthenticatedSubject subject) {
        // 将挑战绑定到签发时的具体身份和版本，换绑或重新启用后旧验证码不可使用。
        return app.id() + ":" + policy.id() + ":" + policy.policyVersion() + ":"
                + subject.association().accountSubjectId() + ":" + subject.association().accountSessionVersion()
                + ":" + subject.association().subjectSessionVersion();
    }
}
