package com.miledock.module.system.controller.admin.permission;

import static com.miledock.framework.common.result.CommonResult.success;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaCheckRole;
import com.miledock.framework.common.page.PageResult;
import com.miledock.framework.common.result.CommonResult;
import com.miledock.module.system.constant.permission.PermissionPermissions;
import com.miledock.module.system.controller.admin.permission.vo.*;
import com.miledock.module.system.service.permission.PermissionService;
import com.miledock.module.user.api.role.RoleCodes;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** 系统权限定义与授权分配接口。 */
@RestController
@RequestMapping("/adminApi/system/permission")
@Tag(name = "系统权限管理")
@RequiredArgsConstructor
public class PermissionController {
    private final PermissionService permissions;

    @GetMapping("/page")
    @Operation(summary = "分页查询权限")
    @SaCheckPermission(PermissionPermissions.QUERY)
    public CommonResult<PageResult<PermissionRespVO>> page(@Valid PermissionPageReqVO query) {
        return success(permissions.page(query));
    }

    @GetMapping("/get")
    @Operation(summary = "查询权限详情")
    @SaCheckPermission(PermissionPermissions.QUERY)
    public CommonResult<PermissionRespVO> get(@RequestParam Long id) {
        return success(permissions.get(id));
    }

    @PostMapping("/create")
    @Operation(summary = "新增权限")
    @SaCheckRole(RoleCodes.SUPER_ADMIN)
    @SaCheckPermission(PermissionPermissions.CREATE)
    public CommonResult<Long> create(@RequestBody @Valid PermissionCreateReqVO request) {
        return success(permissions.create(request));
    }

    @PostMapping("/update")
    @Operation(summary = "编辑权限")
    @SaCheckRole(RoleCodes.SUPER_ADMIN)
    @SaCheckPermission(PermissionPermissions.UPDATE)
    public CommonResult<Boolean> update(@RequestBody @Valid PermissionUpdateReqVO request) {
        permissions.update(request);
        return success(true);
    }

    @PostMapping("/delete")
    @Operation(summary = "删除权限")
    @SaCheckRole(RoleCodes.SUPER_ADMIN)
    @SaCheckPermission(PermissionPermissions.DELETE)
    public CommonResult<Boolean> delete(@RequestBody @Valid PermissionDeleteReqVO request) {
        permissions.delete(request);
        return success(true);
    }

    @PostMapping("/updateStatus")
    @Operation(summary = "变更权限状态")
    @SaCheckRole(RoleCodes.SUPER_ADMIN)
    @SaCheckPermission(PermissionPermissions.UPDATE_STATUS)
    public CommonResult<Boolean> updateStatus(@RequestBody @Valid PermissionStatusReqVO request) {
        permissions.updateStatus(request);
        return success(true);
    }

    @GetMapping("/listUserRoles")
    @Operation(summary = "查询用户角色主键")
    @SaCheckPermission(PermissionPermissions.QUERY)
    public CommonResult<List<Long>> listUserRoles(@RequestParam Long userId) {
        return success(permissions.listUserRoleIds(userId));
    }

    @PostMapping("/assignUserRole")
    @Operation(summary = "整体替换用户角色")
    @SaCheckRole(RoleCodes.SUPER_ADMIN)
    @SaCheckPermission(PermissionPermissions.ASSIGN_USER_ROLE)
    public CommonResult<Boolean> assignUserRole(@RequestBody @Valid UserRoleAssignReqVO request) {
        permissions.assignUserRole(request);
        return success(true);
    }

    @GetMapping("/listRolePermissions")
    @Operation(summary = "查询角色权限主键")
    @SaCheckPermission(PermissionPermissions.QUERY)
    public CommonResult<List<Long>> listRolePermissions(@RequestParam Long roleId) {
        return success(permissions.listRolePermissionIds(roleId));
    }

    @PostMapping("/assignRolePermission")
    @Operation(summary = "整体替换角色权限")
    @SaCheckRole(RoleCodes.SUPER_ADMIN)
    @SaCheckPermission(PermissionPermissions.ASSIGN_ROLE_PERMISSION)
    public CommonResult<Boolean> assignRolePermission(@RequestBody @Valid RolePermissionAssignReqVO request) {
        permissions.assignRolePermission(request);
        return success(true);
    }

    @GetMapping("/getUserPermissions")
    @Operation(summary = "查询用户有效角色与权限")
    @SaCheckPermission(PermissionPermissions.QUERY)
    public CommonResult<UserPermissionRespVO> getUserPermissions(@RequestParam Long userId) {
        return success(permissions.getUserPermissions(userId));
    }
}
