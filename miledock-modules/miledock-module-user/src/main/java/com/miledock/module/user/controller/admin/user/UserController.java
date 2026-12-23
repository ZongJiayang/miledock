package com.miledock.module.user.controller.admin.user;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaCheckRole;

import com.miledock.framework.common.page.PageResult;
import com.miledock.framework.common.result.CommonResult;
import com.miledock.framework.log.annotation.OperationLog;
import com.miledock.module.user.controller.admin.user.vo.UserCreateReqVO;
import com.miledock.module.user.controller.admin.user.vo.UserPageReqVO;
import com.miledock.module.user.controller.admin.user.vo.UserResetReqVO;
import com.miledock.module.user.controller.admin.user.vo.UserRespVO;
import com.miledock.module.user.controller.admin.user.vo.UserStatusReqVO;
import com.miledock.module.user.controller.admin.user.vo.UserUpdateReqVO;
import com.miledock.module.user.service.user.UserService;

import io.swagger.v3.oas.annotations.*;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;

import lombok.RequiredArgsConstructor;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.*;

/** 用户管理接口。 */
@RestController
@RequestMapping("/admin-api/system/user")
@Tag(name = "用户管理")
@RequiredArgsConstructor
public class UserController {
    private final UserService service;

    @GetMapping("/get")
    @Operation(summary = "查询详情")
    @SaCheckPermission("system:user:query")
    public CommonResult<UserRespVO> get(
            @Parameter(description = "记录编号") @RequestParam @Positive long id) {
        return CommonResult.success(service.get(id));
    }

    @PostMapping("/create")
    @Operation(summary = "新增")
    @SaCheckPermission("system:user:create")
    @OperationLog(module = "用户管理", action = "新增")
    public CommonResult<Long> create(@RequestBody @Valid UserCreateReqVO req) {
        return CommonResult.success(service.create(req));
    }

    @PutMapping("/update")
    @Operation(summary = "编辑")
    @SaCheckPermission("system:user:update")
    @SaCheckRole("super_admin")
    @OperationLog(module = "用户管理", action = "编辑")
    public CommonResult<Boolean> update(@RequestBody @Valid UserUpdateReqVO req) {
        service.update(req);
        return CommonResult.success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除")
    @SaCheckPermission("system:user:delete")
    @SaCheckRole("super_admin")
    @OperationLog(module = "用户管理", action = "删除")
    public CommonResult<Boolean> delete(
            @Parameter(description = "记录编号") @RequestParam @Positive long id) {
        service.delete(id);
        return CommonResult.success(true);
    }

    @PutMapping("/update-status")
    @Operation(summary = "变更状态")
    @SaCheckPermission("system:user:update-status")
    @SaCheckRole("super_admin")
    @OperationLog(module = "用户管理", action = "变更状态")
    public CommonResult<Boolean> status(@RequestBody @Valid UserStatusReqVO req) {
        service.status(req);
        return CommonResult.success(true);
    }

    @GetMapping("/page")
    @Operation(summary = "分页查询")
    @SaCheckPermission("system:user:query")
    public CommonResult<PageResult<UserRespVO>> page(@ParameterObject @Valid UserPageReqVO req) {
        return CommonResult.success(service.page(req));
    }

    @PutMapping("/reset-password")
    @Operation(summary = "重置密码")
    @SaCheckPermission("system:user:reset-password")
    @SaCheckRole("super_admin")
    @OperationLog(module = "用户管理", action = "重置密码")
    public CommonResult<Boolean> reset(@RequestBody @Valid UserResetReqVO req) {
        service.reset(req);
        return CommonResult.success(true);
    }
}
