package com.miledock.module.auth.service.auth;

import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_403;
import static com.miledock.framework.common.util.ServiceExceptionUtil.exception;

import com.miledock.framework.common.exception.ErrorCode;
import com.miledock.module.auth.api.app.dto.AppScopeDTO;
import com.miledock.module.auth.controller.client.auth.vo.LoginChallengeReqVO;
import com.miledock.module.auth.controller.client.auth.vo.LoginChallengeRespVO;
import com.miledock.module.auth.controller.client.auth.vo.LoginReqVO;
import com.miledock.module.auth.controller.client.auth.vo.LoginRespVO;
import com.miledock.module.auth.controller.client.auth.vo.RefreshTokenReqVO;
import com.miledock.module.auth.dal.dataobject.LoginPolicyDO;
import com.miledock.module.auth.dal.mapper.LoginPolicyMapper;
import com.miledock.module.auth.dal.redis.LoginAttemptDAO;
import com.miledock.module.auth.service.app.AppService;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 根据应用和策略编排限流、凭据验证及会话签发。 */
@Service
public class LoginServiceImpl implements LoginService {
    private static final String DEFAULT_POLICY = "password";
    private static final ErrorCode RATE_LIMITED = new ErrorCode(429, "登录尝试过于频繁");
    private final AppService apps;
    private final LoginPolicyMapper policies;
    private final LoginAttemptDAO attempts;
    private final AppSessionService sessions;
    private final Map<String, LoginStrategy> strategies;

    public LoginServiceImpl(AppService apps, LoginPolicyMapper policies, LoginAttemptDAO attempts, AppSessionService sessions,
                            List<LoginStrategy> strategies) {
        this.apps = apps;
        this.policies = policies;
        this.attempts = attempts;
        this.sessions = sessions;
        this.strategies = strategies.stream()
                .collect(Collectors.toUnmodifiableMap(strategy -> strategy.authType().name(), Function.identity()));
    }

    @Override
    public LoginRespVO login(LoginReqVO request, String sourceAddress) {
        String identifier = request.getUsername() == null ? request.getIdentifier() : request.getUsername();
        if (!attempts.reserve(sourceAddress, identifier)) {
            throw exception(RATE_LIMITED);
        }
        SelectedLogin selected = select(request.getAppCode(), request.getPolicyCode());
        return selected.strategy().login(selected.app(), selected.policy(), request);
    }

    @Override
    public LoginChallengeRespVO prepare(LoginChallengeReqVO request, String sourceAddress) {
        if (!attempts.reserveChallenge(sourceAddress, request.getIdentifier())) {
            throw exception(RATE_LIMITED);
        }
        SelectedLogin selected = select(request.getAppCode(), request.getPolicyCode());
        return selected.strategy().prepare(selected.app(), selected.policy(), request);
    }

    @Override
    public LoginRespVO refresh(RefreshTokenReqVO request, String sourceAddress) {
        if (!attempts.reserveRefresh(sourceAddress)) {
            throw exception(RATE_LIMITED);
        }
        String appCode = request.appCode() == null ? AppService.SYSTEM : request.appCode();
        return sessions.refresh(appCode, request.refreshToken());
    }

    private SelectedLogin select(String requestedApp, String policyCode) {
        String appCode = requestedApp == null ? AppService.SYSTEM : requestedApp;
        AppScopeDTO app = apps.getEnabledScope(appCode);
        if (app == null) {
            throw exception(HTTP_403);
        }
        String code = policyCode == null ? DEFAULT_POLICY : policyCode;
        LoginPolicyDO policy = policies.findEnabled(app.id(), code);
        LoginStrategy strategy = policy == null ? null : strategies.get(policy.authType());
        if (strategy == null) {
            throw exception(HTTP_403);
        }
        return new SelectedLogin(app, policy, strategy);
    }

    /** 本次请求从服务端配置选择的应用、策略和执行器。 */
    private record SelectedLogin(AppScopeDTO app, LoginPolicyDO policy, LoginStrategy strategy) {}
}
