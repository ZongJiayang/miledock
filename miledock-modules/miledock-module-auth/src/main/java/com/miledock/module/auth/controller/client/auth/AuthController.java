package com.miledock.module.auth.controller.client.auth;

import static com.miledock.framework.common.result.CommonResult.success;

import cn.dev33.satoken.annotation.SaCheckLogin;

import com.miledock.framework.common.result.CommonResult;
import com.miledock.module.auth.controller.client.auth.vo.LoginReqVO;
import com.miledock.module.auth.controller.client.auth.vo.LoginRespVO;
import com.miledock.module.auth.controller.client.auth.vo.RegisterReqVO;
import com.miledock.module.auth.service.auth.AuthService;
import com.miledock.module.system.api.permission.dto.MenuNodeDTO;
import com.miledock.module.system.api.permission.dto.PermissionDTO;
import com.miledock.module.user.api.user.dto.UserRespDTO;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;

import lombok.RequiredArgsConstructor;

import org.springframework.web.bind.annotation.*;

import java.util.List;

/** 认证中心接口。 */
@RestController
@RequestMapping("/client-api/auth")
@Tag(name = "认证中心")
@RequiredArgsConstructor
public class AuthController {
    private final AuthService authService;

    @PostMapping("/register")
    @Operation(summary = "注册")
    public CommonResult<Long> register(@RequestBody @Valid RegisterReqVO req) {
        return success(authService.register(req));
    }

    @PostMapping("/login")
    @Operation(summary = "登录")
    public CommonResult<LoginRespVO> login(@RequestBody @Valid LoginReqVO req) {
        return success(authService.login(req));
    }

    @PostMapping("/logout")
    @Operation(summary = "退出")
    @SaCheckLogin
    public CommonResult<Boolean> logout() {
        authService.logout();
        return success(true);
    }

    @GetMapping("/get-login-status")
    @Operation(summary = "登录状态")
    public CommonResult<Boolean> status() {
        return success(authService.status());
    }

    @GetMapping("/get-user-info")
    @Operation(summary = "当前用户")
    @SaCheckLogin
    public CommonResult<UserRespDTO> current() {
        return success(authService.current());
    }

    @GetMapping("/get-permission-info")
    @Operation(summary = "有效角色及权限")
    @SaCheckLogin
    public CommonResult<PermissionDTO> info() {
        return success(authService.info());
    }

    @GetMapping("/get-menu-tree")
    @Operation(summary = "可访问菜单")
    @SaCheckLogin
    public CommonResult<List<MenuNodeDTO>> tree() {
        return success(authService.tree());
    }
}
