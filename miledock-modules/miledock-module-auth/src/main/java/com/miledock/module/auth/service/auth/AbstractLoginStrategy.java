package com.miledock.module.auth.service.auth;

import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_401;
import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_403;
import static com.miledock.framework.common.util.ServiceExceptionUtil.exception;

import com.miledock.module.auth.api.app.dto.AppScopeDTO;
import com.miledock.module.auth.controller.client.auth.vo.LoginChallengeReqVO;
import com.miledock.module.auth.controller.client.auth.vo.LoginChallengeRespVO;
import com.miledock.module.auth.controller.client.auth.vo.LoginReqVO;
import com.miledock.module.auth.controller.client.auth.vo.LoginRespVO;
import com.miledock.module.auth.dal.dataobject.LoginPolicyDO;
import com.miledock.module.auth.controller.client.auth.vo.LoginChallengeReqVO;
import com.miledock.module.auth.controller.client.auth.vo.LoginChallengeRespVO;
import com.miledock.module.auth.controller.client.auth.vo.LoginReqVO;
import com.miledock.module.auth.controller.client.auth.vo.LoginRespVO;
import com.miledock.module.auth.dal.dataobject.LoginPolicyDO;
import com.miledock.module.auth.enums.LoginAuthType;
import com.miledock.module.auth.service.account.AuthenticatedSubject;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;

/** 登录模板固定各渠道的参数校验、身份认证和签发顺序。 */
@RequiredArgsConstructor
public abstract class AbstractLoginStrategy implements LoginStrategy {
    private final AppSessionService sessions;

    @Override
    public final LoginRespVO login(AppScopeDTO app, LoginPolicyDO policy, LoginReqVO request) {
        // 第一步：校验当前渠道需要的凭据。
        validate(request);

        // 第二步：核验凭据，并确认它属于策略允许的本地业务身份。
        AuthenticatedSubject subject = authenticate(app, policy, request);
        if (subject == null) {
            throw exception(HTTP_401);
        }

        // 第三步：签发前统一复核应用、策略和身份状态。
        LoginRespVO session = sessions.issue(app, policy, subject);
        HttpServletRequest servletRequest = currentRequest();
        if (servletRequest != null) {
            servletRequest.setAttribute(LoginServiceImpl.LOGIN_SUBJECT_ATTRIBUTE, subject);
        }
        return session;
    }

    @Override
    public LoginChallengeRespVO prepare(AppScopeDTO app, LoginPolicyDO policy, LoginChallengeReqVO request) {
        throw exception(HTTP_403);
    }

    private HttpServletRequest currentRequest() {
        org.springframework.web.context.request.ServletRequestAttributes attributes =
                (org.springframework.web.context.request.ServletRequestAttributes)
                        org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
        return attributes == null ? null : attributes.getRequest();
    }

    /** 校验本渠道所需的凭据参数。 */
    protected abstract void validate(LoginReqVO request);

    /** 执行渠道验密并定位现有的业务身份。 */
    protected abstract AuthenticatedSubject authenticate(AppScopeDTO app, LoginPolicyDO policy, LoginReqVO request);
}
