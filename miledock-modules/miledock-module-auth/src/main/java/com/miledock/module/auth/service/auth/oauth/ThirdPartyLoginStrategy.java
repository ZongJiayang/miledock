package com.miledock.module.auth.service.auth.oauth;

import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_400;
import static com.miledock.framework.common.util.ServiceExceptionUtil.exception;
import static com.miledock.module.auth.dal.redis.LoginChallengeDAO.TTL;

import com.miledock.module.auth.api.app.dto.AppScopeDTO;
import com.miledock.module.auth.controller.client.auth.vo.*;
import com.miledock.module.auth.dal.dataobject.LoginPolicyDO;
import com.miledock.module.auth.dal.redis.LoginChallengeDAO;
import com.miledock.module.auth.enums.LoginAuthType;
import com.miledock.module.auth.enums.LoginIdentityType;
import com.miledock.module.auth.service.account.AuthenticatedSubject;
import com.miledock.module.auth.service.account.LoginIdentityService;
import com.miledock.module.auth.service.auth.AbstractLoginStrategy;
import com.miledock.module.auth.service.auth.AppSessionService;

/** 共用第三方挑战和账号匹配流程，具体换票交给提供方。 */
public final class ThirdPartyLoginStrategy extends AbstractLoginStrategy {
    private final OAuthProvider provider;
    private final LoginIdentityService identities;
    private final LoginChallengeDAO challenges;

    public ThirdPartyLoginStrategy(AppSessionService sessions, OAuthProvider provider,
                                   LoginIdentityService identities, LoginChallengeDAO challenges) {
        super(sessions);
        this.provider = provider;
        this.identities = identities;
        this.challenges = challenges;
    }

    @Override
    public LoginAuthType authType() {
        return provider.authType();
    }

    @Override
    public LoginChallengeRespVO prepare(AppScopeDTO app, LoginPolicyDO policy, LoginChallengeReqVO request) {
        identities.requireAllowed(policy, LoginIdentityType.OPEN_ID);
        String scope = scope(app, policy);
        String id = LoginChallengeDAO.randomValue();
        String state = LoginChallengeDAO.randomValue();
        String verifier = LoginChallengeDAO.randomValue();
        String authorizeUrl = provider.authorizationUrl(state, verifier);
        challenges.saveAuthorization(scope, id, state, verifier);
        return new LoginChallengeRespVO(id, TTL.toSeconds(), state, authorizeUrl);
    }

    @Override
    protected void validate(LoginReqVO request) {
        if (request.getChallengeId() == null || request.getState() == null
                || request.getAuthorizationCode() == null || request.getAuthorizationCode().isBlank()) {
            throw exception(HTTP_400);
        }
    }

    @Override
    protected AuthenticatedSubject authenticate(AppScopeDTO app, LoginPolicyDO policy, LoginReqVO request) {
        identities.requireAllowed(policy, LoginIdentityType.OPEN_ID);
        String identityScope = provider.identityScope();
        // 独立挑战标识应留在发起授权的客户端会话中，不经过第三方回调。
        String verifier = challenges.consumeAuthorization(scope(app, policy), request.getChallengeId(), request.getState());
        if (verifier == null) {
            return null;
        }
        String subject = provider.verifyCode(request.getAuthorizationCode(), request.getState(), verifier);
        return identities.resolve(policy, LoginIdentityType.OPEN_ID, identityScope, subject);
    }

    private String scope(AppScopeDTO app, LoginPolicyDO policy) {
        return app.id() + ":" + policy.id() + ":" + policy.policyVersion() + ":" + provider.identityScope();
    }
}
