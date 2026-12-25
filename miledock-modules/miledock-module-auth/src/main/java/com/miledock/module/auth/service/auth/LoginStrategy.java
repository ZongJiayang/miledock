package com.miledock.module.auth.service.auth;

import com.miledock.module.auth.api.app.dto.AppScopeDTO;
import com.miledock.module.auth.controller.client.auth.vo.LoginChallengeReqVO;
import com.miledock.module.auth.controller.client.auth.vo.LoginChallengeRespVO;
import com.miledock.module.auth.controller.client.auth.vo.LoginReqVO;
import com.miledock.module.auth.controller.client.auth.vo.LoginRespVO;
import com.miledock.module.auth.dal.dataobject.LoginPolicyDO;
import com.miledock.module.auth.enums.LoginAuthType;

/** 按应用策略验证登录凭据并识别业务身份。 */
public interface LoginStrategy {
    /** 返回策略表中的认证方式编码。 */
    LoginAuthType authType();

    /** 按渠道模板完成凭据验证及会话签发。 */
    LoginRespVO login(AppScopeDTO app, LoginPolicyDO policy, LoginReqVO request);

    /** 为需要前置步骤的渠道创建临时挑战。 */
    LoginChallengeRespVO prepare(AppScopeDTO app, LoginPolicyDO policy, LoginChallengeReqVO request);
}
