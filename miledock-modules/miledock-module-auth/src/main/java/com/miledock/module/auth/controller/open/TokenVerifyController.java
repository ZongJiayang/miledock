package com.miledock.module.auth.controller.open;

import static com.miledock.framework.common.result.CommonResult.success;
import static com.miledock.module.auth.framework.TokenVerificationAccess.SERVICE_TOKEN_HEADER;

import com.miledock.framework.common.result.CommonResult;
import com.miledock.module.auth.controller.open.vo.TokenVerifyReqVO;
import com.miledock.module.auth.controller.open.vo.TokenVerifyRespVO;
import com.miledock.module.auth.framework.TokenVerificationAccess;
import com.miledock.module.auth.service.auth.AppSessionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 面向受信网关的访问令牌验票接口。 */
@RestController
@RequestMapping("/open-api/auth")
@Tag(name = "认证开放接口")
@RequiredArgsConstructor
public class TokenVerifyController {
    private final TokenVerificationAccess access;
    private final AppSessionService sessions;

    @PostMapping("/verify-token")
    @Operation(summary = "验证访问令牌及目标应用")
    public ResponseEntity<CommonResult<TokenVerifyRespVO>> verifyToken(
            @RequestHeader(value = SERVICE_TOKEN_HEADER, required = false) String serviceToken,
            @RequestBody @Valid TokenVerifyReqVO request) {
        access.check(serviceToken);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(success(sessions.verify(request.getAppCode())));
    }
}
