package com.miledock.module.auth.controller.client.auth;

import cn.dev33.satoken.annotation.SaCheckLogin;

import com.miledock.framework.common.result.CommonResult;
import com.miledock.module.auth.controller.client.auth.vo.LoginReqVO;
import com.miledock.module.auth.controller.client.auth.vo.LoginRespVO;
import com.miledock.module.auth.controller.client.auth.vo.RegisterReqVO;
import com.miledock.module.auth.service.auth.AuthService;
import com.miledock.module.system.api.permission.dto.MenuNodeDTO;
import com.miledock.module.system.api.permission.dto.PermissionDTO;
import com.miledock.module.user.api.user.dto.UserRespDTO;

import io.swagger.v3.oas.annotations.*;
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
    private final AuthService service;

    @PostMapping("/register")
    @Operation(summary = "注册")
    public CommonResult<Long> register(@RequestBody @Valid RegisterReqVO req) {
        return CommonResult.success(service.register(req));
    }

    @PostMapping("/login")
    @Operation(summary = "登录")
    public CommonResult<LoginRespVO> login(@RequestBody @Valid LoginReqVO req) {
        return CommonResult.success(service.login(req));
    }

    @PostMapping("/logout")
    @Operation(summary = "退出")
    @SaCheckLogin
    public CommonResult<Boolean> logout() {
        service.logout();
        return CommonResult.success(true);
    }

    @GetMapping("/get-login-status")
    @Operation(summary = "登录状态")
    public CommonResult<Boolean> status() {
        return CommonResult.success(service.status());
    }

    @GetMapping("/get-user-info")
    @Operation(summary = "当前用户")
    @SaCheckLogin
    public CommonResult<UserRespDTO> current() {
        return CommonResult.success(service.current());
    }

    @GetMapping("/get-permission-info")
    @Operation(summary = "有效角色及权限")
    @SaCheckLogin
    public CommonResult<PermissionDTO> info() {
        return CommonResult.success(service.info());
    }

    @GetMapping("/get-menu-tree")
    @Operation(summary = "可访问菜单")
    @SaCheckLogin
    public CommonResult<List<MenuNodeDTO>> tree() {
        return CommonResult.success(service.tree());
    }
}
