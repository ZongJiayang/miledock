package com.miledock.module.auth.controller.client.auth;

import static com.miledock.framework.common.result.CommonResult.success;

import cn.dev33.satoken.annotation.SaCheckLogin;
import com.miledock.framework.common.result.CommonResult;
import com.miledock.module.auth.controller.client.auth.vo.LoginChallengeReqVO;
import com.miledock.module.auth.controller.client.auth.vo.LoginChallengeRespVO;
import com.miledock.module.auth.controller.client.auth.vo.LoginReqVO;
import com.miledock.module.auth.controller.client.auth.vo.LoginRespVO;
import com.miledock.module.auth.controller.client.auth.vo.RefreshTokenReqVO;
import com.miledock.module.auth.controller.client.auth.vo.RegisterReqVO;
import com.miledock.module.auth.controller.client.auth.vo.RegisterRespVO;
import com.miledock.module.auth.controller.client.auth.vo.UserInfoRespVO;
import com.miledock.module.auth.service.auth.AppSessionService;
import com.miledock.module.auth.service.auth.LoginService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 客户端统一登录、会话与身份接口。 */
@RestController
@RequestMapping("/clientApi/auth")
@Tag(name = "认证中心")
@RequiredArgsConstructor
public class ClientAuthController {
    private final LoginService login;
    private final AppSessionService sessions;

    @PostMapping("/loginChallenge")
    @Operation(summary = "准备验证码或第三方登录")
    public ResponseEntity<CommonResult<LoginChallengeRespVO>> challenge(
            @RequestBody @Valid LoginChallengeReqVO request, HttpServletRequest servletRequest) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(success(login.prepare(request, servletRequest.getRemoteAddr())));
    }

    @PostMapping("/login")
    @Operation(summary = "统一登录")
    public ResponseEntity<CommonResult<LoginRespVO>> login(
            @RequestBody @Valid LoginReqVO request, HttpServletRequest servletRequest) {
        LoginRespVO session = login.login(request, servletRequest);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(success(session));
    }

    @PostMapping("/register")
    @Operation(summary = "平台用户名注册")
    public ResponseEntity<CommonResult<RegisterRespVO>> register(
            @RequestBody @Valid RegisterReqVO request, HttpServletRequest servletRequest) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(success(login.register(request, servletRequest)));
    }

    @PostMapping("/refresh")
    @Operation(summary = "续签登录令牌")
    public ResponseEntity<CommonResult<LoginRespVO>> refresh(
            @RequestBody @Valid RefreshTokenReqVO request, HttpServletRequest servletRequest) {
        LoginRespVO session = login.refresh(request, servletRequest.getRemoteAddr());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(success(session));
    }

    @GetMapping("/getUserInfo")
    @Operation(summary = "查询当前登录身份")
    @SaCheckLogin
    public ResponseEntity<CommonResult<UserInfoRespVO>> getUserInfo() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(success(sessions.currentUserInfo()));
    }

    @PostMapping("/logout")
    @Operation(summary = "退出当前登录")
    @SaCheckLogin
    public ResponseEntity<CommonResult<Boolean>> logout() {
        sessions.logout();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(success(true));
    }
}
