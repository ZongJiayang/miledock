package com.miledock.module.auth.service.auth;

import com.miledock.module.auth.controller.client.auth.vo.LoginChallengeReqVO;
import com.miledock.module.auth.controller.client.auth.vo.LoginChallengeRespVO;
import com.miledock.module.auth.controller.client.auth.vo.LoginReqVO;
import com.miledock.module.auth.controller.client.auth.vo.LoginRespVO;
import com.miledock.module.auth.controller.client.auth.vo.RefreshTokenReqVO;
import com.miledock.module.auth.controller.client.auth.vo.RegisterReqVO;
import com.miledock.module.auth.controller.client.auth.vo.RegisterRespVO;

import jakarta.servlet.http.HttpServletRequest;

/** 统一登录入口，按应用策略选择凭据验证方式。 */
public interface LoginService {
    /** 对来源执行限流，核验应用及身份后签发访问令牌和刷新令牌。 */
    LoginRespVO login(LoginReqVO request, HttpServletRequest servletRequest);

    /** 准备当前策略所需的验证码或第三方授权挑战。 */
    LoginChallengeRespVO prepare(LoginChallengeReqVO request, String sourceAddress);

    /** 消费刷新令牌，复核会话权限并签发新的令牌。 */
    LoginRespVO refresh(RefreshTokenReqVO request, String sourceAddress);

    /** 平台用户名注册：服务端哈希后调用 md_register 建号并绑定 user 角色。 */
    RegisterRespVO register(RegisterReqVO request, HttpServletRequest servletRequest);
}
