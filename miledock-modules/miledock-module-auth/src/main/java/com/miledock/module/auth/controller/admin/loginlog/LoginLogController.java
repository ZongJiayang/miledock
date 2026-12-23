package com.miledock.module.auth.controller.admin.loginlog;

import cn.dev33.satoken.annotation.SaCheckPermission;

import com.miledock.framework.common.page.PageParam;
import com.miledock.framework.common.page.PageResult;
import com.miledock.framework.common.result.CommonResult;
import com.miledock.module.auth.controller.admin.loginlog.vo.LoginLogRespVO;
import com.miledock.module.auth.service.loginlog.LoginLogService;

import io.swagger.v3.oas.annotations.*;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;

import lombok.RequiredArgsConstructor;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.*;

/** 登录日志接口。 */
@RestController
@RequestMapping("/admin-api/system/login-log")
@Tag(name = "登录日志")
@RequiredArgsConstructor
public class LoginLogController {
    private final LoginLogService service;

    @GetMapping("/page")
    @Operation(summary = "查询登录日志")
    @SaCheckPermission("system:login-log:query")
    public CommonResult<PageResult<LoginLogRespVO>> page(@ParameterObject @Valid PageParam req) {
        return CommonResult.success(service.page(req));
    }
}
