package com.miledock.module.system.controller.admin.user;

import static com.miledock.framework.common.result.CommonResult.success;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaCheckRole;
import com.miledock.framework.common.page.PageResult;
import com.miledock.framework.common.result.CommonResult;
import com.miledock.module.system.constant.permission.UserPermissions;
import com.miledock.module.system.controller.admin.user.vo.*;
import com.miledock.module.system.service.user.UserService;
import com.miledock.module.user.api.role.RoleCodes;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/** 系统用户管理接口。 */
@RestController
@RequestMapping("/adminApi/system/user")
@Tag(name = "系统用户管理")
@RequiredArgsConstructor
public class UserController {
    private final UserService users;

    @GetMapping("/page")
    @Operation(summary = "分页查询用户")
    @SaCheckPermission(UserPermissions.QUERY)
    public CommonResult<PageResult<UserRespVO>> page(@Valid UserPageReqVO query) {
        return success(users.page(query));
    }

    @GetMapping("/get")
    @Operation(summary = "查询用户详情")
    @SaCheckPermission(UserPermissions.QUERY)
    public CommonResult<UserRespVO> get(@RequestParam Long id) {
        return success(users.get(id));
    }

    @PostMapping("/create")
    @Operation(summary = "新增用户")
    @SaCheckPermission(UserPermissions.CREATE)
    public CommonResult<Long> create(@RequestBody @Valid UserCreateReqVO request) {
        return success(users.create(request));
    }

    @PostMapping("/update")
    @Operation(summary = "编辑用户")
    @SaCheckRole(RoleCodes.SUPER_ADMIN)
    @SaCheckPermission(UserPermissions.UPDATE)
    public CommonResult<Boolean> update(@RequestBody @Valid UserUpdateReqVO request) {
        users.update(request);
        return success(true);
    }

    @PostMapping("/delete")
    @Operation(summary = "删除用户")
    @SaCheckRole(RoleCodes.SUPER_ADMIN)
    @SaCheckPermission(UserPermissions.DELETE)
    public CommonResult<Boolean> delete(@RequestBody @Valid UserDeleteReqVO request) {
        users.delete(request);
        return success(true);
    }

    @PostMapping("/updateStatus")
    @Operation(summary = "变更用户状态")
    @SaCheckRole(RoleCodes.SUPER_ADMIN)
    @SaCheckPermission(UserPermissions.UPDATE_STATUS)
    public CommonResult<Boolean> updateStatus(@RequestBody @Valid UserStatusReqVO request) {
        users.updateStatus(request);
        return success(true);
    }
}
