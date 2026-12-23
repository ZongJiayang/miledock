package com.miledock.module.user.controller.admin.user;

import static com.miledock.framework.common.result.CommonResult.success;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaCheckRole;

import com.miledock.framework.common.page.PageResult;
import com.miledock.framework.common.result.CommonResult;
import com.miledock.module.user.api.role.RoleCodes;
import com.miledock.module.user.constant.permission.UserPermissions;
import com.miledock.module.user.controller.admin.user.vo.UserCreateReqVO;
import com.miledock.module.user.controller.admin.user.vo.UserPageReqVO;
import com.miledock.module.user.controller.admin.user.vo.UserResetReqVO;
import com.miledock.module.user.controller.admin.user.vo.UserRespVO;
import com.miledock.module.user.controller.admin.user.vo.UserStatusReqVO;
import com.miledock.module.user.controller.admin.user.vo.UserUpdateReqVO;
import com.miledock.module.user.service.user.UserService;

import io.swagger.v3.oas.annotations.Operation;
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
    private final UserService userService;

    @GetMapping("/get")
    @Operation(summary = "查询用户详情")
    @SaCheckPermission(UserPermissions.QUERY)
    public CommonResult<UserRespVO> get(@RequestParam @Positive long id) {
        return success(userService.get(id));
    }

    @PostMapping("/create")
    @Operation(summary = "新增用户")
    @SaCheckPermission(UserPermissions.CREATE)
    public CommonResult<Long> create(@RequestBody @Valid UserCreateReqVO req) {
        return success(userService.create(req));
    }

    @PutMapping("/update")
    @Operation(summary = "修改用户")
    @SaCheckPermission(UserPermissions.UPDATE)
    @SaCheckRole(RoleCodes.SUPER_ADMIN)
    public CommonResult<Boolean> update(@RequestBody @Valid UserUpdateReqVO req) {
        userService.update(req);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除用户")
    @SaCheckPermission(UserPermissions.DELETE)
    @SaCheckRole(RoleCodes.SUPER_ADMIN)
    public CommonResult<Boolean> delete(@RequestParam @Positive long id) {
        userService.delete(id);
        return success(true);
    }

    @PutMapping("/update-status")
    @Operation(summary = "修改用户状态")
    @SaCheckPermission(UserPermissions.UPDATE_STATUS)
    @SaCheckRole(RoleCodes.SUPER_ADMIN)
    public CommonResult<Boolean> status(@RequestBody @Valid UserStatusReqVO req) {
        userService.status(req);
        return success(true);
    }

    @GetMapping("/page")
    @Operation(summary = "分页查询用户")
    @SaCheckPermission(UserPermissions.QUERY)
    public CommonResult<PageResult<UserRespVO>> page(@ParameterObject @Valid UserPageReqVO req) {
        return success(userService.page(req));
    }

    @PutMapping("/reset-password")
    @Operation(summary = "重置密码")
    @SaCheckPermission(UserPermissions.RESET_PASSWORD)
    @SaCheckRole(RoleCodes.SUPER_ADMIN)
    public CommonResult<Boolean> reset(@RequestBody @Valid UserResetReqVO req) {
        userService.reset(req);
        return success(true);
    }
}
