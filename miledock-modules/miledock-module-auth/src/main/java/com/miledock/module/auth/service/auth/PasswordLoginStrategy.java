package com.miledock.module.auth.service.auth;

import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_400;
import static com.miledock.framework.common.util.ServiceExceptionUtil.exception;

import com.miledock.module.auth.api.app.dto.AppScopeDTO;
import com.miledock.module.auth.controller.client.auth.vo.LoginReqVO;
import com.miledock.module.auth.dal.dataobject.LoginPolicyDO;
import com.miledock.module.auth.enums.LoginAuthType;
import com.miledock.module.auth.service.account.AuthenticatedSubject;
import com.miledock.module.auth.service.account.PasswordAccountService;
import org.springframework.stereotype.Component;

/** 校验应用策略范围内的 Auth 自有用户名密码。 */
@Component
public class PasswordLoginStrategy extends AbstractLoginStrategy {
    private final PasswordAccountService passwords;

    public PasswordLoginStrategy(AppSessionService sessions, PasswordAccountService passwords) {
        super(sessions);
        this.passwords = passwords;
    }

    @Override
    public LoginAuthType authType() {
        return LoginAuthType.PASSWORD;
    }

    @Override
    protected void validate(LoginReqVO request) {
        if (request.getUsername() == null || request.getPassword() == null || request.getPassword().isBlank()) {
            throw exception(HTTP_400);
        }
    }

    @Override
    protected AuthenticatedSubject authenticate(AppScopeDTO app, LoginPolicyDO policy, LoginReqVO request) {
        return passwords.authenticateForLogin(app.subjectSource(), app.subjectScope(),
                app.subjectType(), policy.identityType(), request.getUsername(), request.getPassword());
    }
}
