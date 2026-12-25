package com.miledock.module.auth.controller.client.auth;

import static com.miledock.framework.common.result.CommonResult.success;

import com.miledock.framework.common.result.CommonResult;
import com.miledock.module.auth.controller.client.auth.vo.LoginChallengeReqVO;
import com.miledock.module.auth.controller.client.auth.vo.LoginChallengeRespVO;
import com.miledock.module.auth.controller.client.auth.vo.LoginReqVO;
import com.miledock.module.auth.controller.client.auth.vo.LoginRespVO;
import com.miledock.module.auth.controller.client.auth.vo.RefreshTokenReqVO;
import com.miledock.module.auth.service.auth.LoginService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 客户端统一登录接口。 */
@RestController
@RequestMapping("/client-api/auth")
@Tag(name = "认证中心")
@RequiredArgsConstructor
public class ClientAuthController {
    private final LoginService login;

    @PostMapping("/login/challenge")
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
        LoginRespVO session = login.login(request, servletRequest.getRemoteAddr());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(success(session));
    }

    @PostMapping("/refresh")
    @Operation(summary = "续签登录令牌")
    public ResponseEntity<CommonResult<LoginRespVO>> refresh(
            @RequestBody @Valid RefreshTokenReqVO request, HttpServletRequest servletRequest) {
        LoginRespVO session = login.refresh(request, servletRequest.getRemoteAddr());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(success(session));
    }

}
