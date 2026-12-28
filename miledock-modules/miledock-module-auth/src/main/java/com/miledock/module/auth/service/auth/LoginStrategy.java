package com.miledock.module.auth.service.auth;

import com.miledock.module.auth.api.app.dto.AppScopeDTO;
import com.miledock.module.auth.controller.client.auth.vo.LoginChallengeReqVO;
import com.miledock.module.auth.controller.client.auth.vo.LoginChallengeRespVO;
import com.miledock.module.auth.controller.client.auth.vo.LoginReqVO;
import com.miledock.module.auth.controller.client.auth.vo.LoginRespVO;
import com.miledock.module.auth.dal.dataobject.LoginPolicyDO;
import com.miledock.module.auth.enums.LoginAuthType;

/** 各认证方式的实现契约，只校验凭据并定位业务身份。 */
public interface LoginStrategy {
    LoginAuthType authType();

    LoginRespVO login(AppScopeDTO app, LoginPolicyDO policy, LoginReqVO request);

    LoginChallengeRespVO prepare(AppScopeDTO app, LoginPolicyDO policy, LoginChallengeReqVO request);
}
