package com.miledock.module.auth.service.auth;

import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_403;
import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_409;
import static com.miledock.framework.common.util.ServiceExceptionUtil.exception;

import com.miledock.framework.common.exception.ErrorCode;
import com.miledock.module.auth.api.account.dto.AccountSubjectDTO;
import com.miledock.module.auth.api.app.dto.AppScopeDTO;
import com.miledock.module.auth.controller.client.auth.vo.LoginChallengeReqVO;
import com.miledock.module.auth.controller.client.auth.vo.LoginChallengeRespVO;
import com.miledock.module.auth.controller.client.auth.vo.LoginReqVO;
import com.miledock.module.auth.controller.client.auth.vo.LoginRespVO;
import com.miledock.module.auth.controller.client.auth.vo.RefreshTokenReqVO;
import com.miledock.module.auth.controller.client.auth.vo.RegisterReqVO;
import com.miledock.module.auth.controller.client.auth.vo.RegisterRespVO;
import com.miledock.module.auth.dal.dataobject.LoginLogDO;
import com.miledock.module.auth.dal.dataobject.LoginPolicyDO;
import com.miledock.module.auth.dal.mapper.AuthSessionMapper;
import com.miledock.module.auth.dal.mapper.LoginPolicyMapper;
import com.miledock.module.auth.dal.redis.LoginAttemptDAO;
import com.miledock.module.auth.enums.LoginAuthType;
import com.miledock.module.auth.service.account.AuthenticatedSubject;
import com.miledock.module.auth.service.account.PasswordAccountService;
import com.miledock.module.auth.service.app.AppService;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.MDC;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 根据应用和策略编排限流、凭据验证、会话签发及登录审计。 */
@Service
public class LoginServiceImpl implements LoginService {
    private static final ErrorCode RATE_LIMITED = new ErrorCode(429, "登录尝试过于频繁");
    static final String LOGIN_SUBJECT_ATTRIBUTE = LoginServiceImpl.class.getName() + ".SUBJECT";
    private final AppService apps;
    private final LoginPolicyMapper policies;
    private final LoginAttemptDAO attempts;
    private final AppSessionService sessions;
    private final AuthSessionMapper sessionLogs;
    private final PasswordAccountService passwords;
    private final Map<String, LoginStrategy> strategies;

    public LoginServiceImpl(AppService apps, LoginPolicyMapper policies, LoginAttemptDAO attempts,
                            AppSessionService sessions, AuthSessionMapper sessionLogs,
                            PasswordAccountService passwords, List<LoginStrategy> strategies) {
        this.apps = apps;
        this.policies = policies;
        this.attempts = attempts;
        this.sessions = sessions;
        this.sessionLogs = sessionLogs;
        this.passwords = passwords;
        this.strategies = strategies.stream()
                .collect(Collectors.toUnmodifiableMap(strategy -> strategy.authType().name(), Function.identity()));
    }

    @Override
    public LoginRespVO login(LoginReqVO request, HttpServletRequest servletRequest) {
        String sourceAddress = servletRequest.getRemoteAddr();
        String identifier = request.getUsername() == null ? request.getIdentifier() : request.getUsername();
        if (!attempts.reserve(sourceAddress, identifier)) {
            recordResult(request.getAppCode(), request.getPolicyCode(), null, identifier,
                    null, "FAILURE", "RATE_LIMITED", servletRequest);
            throw exception(RATE_LIMITED);
        }
        String policyCode = request.getPolicyCode() == null ? AppService.PASSWORD_POLICY_CODE : request.getPolicyCode();
        SelectedLogin selected = select(request.getAppCode(), policyCode, servletRequest);
        LoginRespVO session;
        try {
            session = selected.strategy().login(selected.app(), selected.policy(), request);
        } catch (RuntimeException ex) {
            recordResult(selected.app().appCode(), policyCode, selected.policy().identityType().name(),
                    identifier, selected.policy().authType(), "FAILURE", "INVALID_CREDENTIAL", servletRequest);
            throw ex;
        }
        recordResult(selected.app().appCode(), policyCode, selected.policy().identityType().name(),
                identifier, selected.policy().authType(), "SUCCESS", null, servletRequest);
        return session;
    }

    @Override
    public LoginChallengeRespVO prepare(LoginChallengeReqVO request, String sourceAddress) {
        if (!attempts.reserveChallenge(sourceAddress, request.getIdentifier())) {
            throw exception(RATE_LIMITED);
        }
        SelectedLogin selected = select(request.getAppCode(), request.getPolicyCode(), null);
        return selected.strategy().prepare(selected.app(), selected.policy(), request);
    }

    @Override
    public RegisterRespVO register(RegisterReqVO request, HttpServletRequest servletRequest) {
        String sourceAddress = servletRequest == null ? "" : servletRequest.getRemoteAddr();
        if (!attempts.reserveRegister(sourceAddress, request.username())) {
            throw exception(RATE_LIMITED);
        }
        try {
            // 服务端统一哈希后调用 md_register，用户名唯一冲突归一为 409，不泄露底层约束细节。
            long userId = passwords.registerPlatformUser(request.username(), request.password(), request.displayName());
            return new RegisterRespVO(userId);
        } catch (DuplicateKeyException ex) {
            throw exception(HTTP_409);
        }
    }

    @Override
    public LoginRespVO refresh(RefreshTokenReqVO request, String sourceAddress) {
        if (!attempts.reserveRefresh(sourceAddress)) {
            throw exception(RATE_LIMITED);
        }
        String appCode = request.appCode() == null ? AppService.BUILTIN_APP_KEY : request.appCode();
        return sessions.refresh(appCode, request.refreshToken());
    }

    /** 记录客户端登录结果，标识值脱敏保存，不记录凭据或令牌。 */
    private void recordResult(String appCode, String policyCode, String identityType, String identifier,
                              LoginAuthType authType, String result, String reasonCode, HttpServletRequest request) {
        AppScopeDTO app = appCode == null ? apps.getEnabledScope(AppService.BUILTIN_APP_KEY)
                : apps.getEnabledScope(appCode);
        LoginPolicyDO policy = app == null || policyCode == null ? null : policies.findEnabled(app.id(), policyCode);
        Long accountId = null;
        Long accountSubjectId = null;
        if ("SUCCESS".equals(result) && request != null) {
            AuthenticatedSubject subject = (AuthenticatedSubject) request.getAttribute(LOGIN_SUBJECT_ATTRIBUTE);
            if (subject != null) {
                AccountSubjectDTO association = subject.association();
                accountId = association.accountId();
                accountSubjectId = association.accountSubjectId();
            }
        }
        sessionLogs.insertLoginLog(new LoginLogDO(accountId, app == null ? null : app.id(),
                policy == null ? null : policy.id(), accountSubjectId, identityType, mask(identifier),
                authType == null ? null : authType.name(), result, reasonCode, null,
                request == null ? null : request.getRemoteAddr(),
                request == null ? null : truncate(request.getHeader("User-Agent"), 512),
                MDC.get("traceId"), OffsetDateTime.now(ZoneOffset.UTC)));
    }

    private String mask(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        int length = value.length();
        return length <= 1 ? "*" : value.charAt(0) + "***" + value.charAt(length - 1);
    }

    private String truncate(String value, int max) {
        return value == null ? null : value.substring(0, Math.min(value.length(), max));
    }

    private SelectedLogin select(String requestedApp, String policyCode, HttpServletRequest request) {
        String appCode = requestedApp == null ? AppService.BUILTIN_APP_KEY : requestedApp;
        AppScopeDTO app = apps.getEnabledScope(appCode);
        LoginPolicyDO policy = app == null ? null
                : policies.findEnabled(app.id(), policyCode == null ? AppService.PASSWORD_POLICY_CODE : policyCode);
        LoginStrategy strategy = policy == null ? null : strategies.get(policy.authType().name());
        if (app == null || strategy == null) {
            recordResult(requestedApp, policyCode, null, null, null, "FAILURE", "POLICY_UNAVAILABLE", request);
            throw exception(HTTP_403);
        }
        return new SelectedLogin(app, policy, strategy);
    }

    /** 本次请求从服务端配置选择的应用、策略和执行器。 */
    private record SelectedLogin(AppScopeDTO app, LoginPolicyDO policy, LoginStrategy strategy) {}
}
