package com.miledock.module.system.controller.admin.permission;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaCheckRole;

import com.miledock.framework.common.result.CommonResult;
import com.miledock.framework.log.annotation.OperationLog;
import com.miledock.module.system.api.permission.dto.MenuNodeDTO;
import com.miledock.module.system.api.permission.dto.PermissionDTO;
import com.miledock.module.system.controller.admin.permission.vo.RoleMenuReqVO;
import com.miledock.module.system.controller.admin.permission.vo.UserRoleReqVO;
import com.miledock.module.system.service.permission.PermissionService;

import io.swagger.v3.oas.annotations.*;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;

import lombok.RequiredArgsConstructor;

import org.springframework.web.bind.annotation.*;

import java.util.List;

/** 权限管理接口。 */
@RestController
@RequestMapping("/admin-api/system/permission")
@Tag(name = "权限管理")
@RequiredArgsConstructor
public class PermissionController {
    private final PermissionService service;

    @GetMapping("/list-user-roles")
    @Operation(summary = "查询用户角色")
    @SaCheckPermission("system:permission:query")
    public CommonResult<List<Long>> roleIds(
            @Parameter(description = "用户编号") @RequestParam @Positive long userId) {
        return CommonResult.success(service.roleIds(userId));
    }

    @PostMapping("/assign-user-role")
    @Operation(summary = "分配角色")
    @SaCheckPermission("system:permission:assign-user-role")
    @SaCheckRole("super_admin")
    @OperationLog(module = "权限管理", action = "分配角色")
    public CommonResult<Boolean> assignUser(@RequestBody @Valid UserRoleReqVO req) {
        service.assignUser(req);
        return CommonResult.success(true);
    }

    @GetMapping("/list-role-menus")
    @Operation(summary = "查询角色菜单")
    @SaCheckPermission("system:permission:query")
    public CommonResult<List<Long>> menuIds(
            @Parameter(description = "角色编号") @RequestParam @Positive long roleId) {
        return CommonResult.success(service.menuIds(roleId));
    }

    @PostMapping("/assign-role-menu")
    @Operation(summary = "分配菜单")
    @SaCheckPermission("system:permission:assign-role-menu")
    @SaCheckRole("super_admin")
    @OperationLog(module = "权限管理", action = "分配菜单")
    public CommonResult<Boolean> assignRole(@RequestBody @Valid RoleMenuReqVO req) {
        service.assignRole(req);
        return CommonResult.success(true);
    }

    @GetMapping("/get-user-permissions")
    @Operation(summary = "查询有效角色与权限")
    @SaCheckPermission("system:permission:query")
    public CommonResult<PermissionDTO> info(
            @Parameter(description = "用户编号") @RequestParam @Positive long userId) {
        return CommonResult.success(service.info(userId));
    }

    @GetMapping("/get-user-menu-tree")
    @Operation(summary = "查询用户菜单")
    @SaCheckPermission("system:permission:query")
    public CommonResult<List<MenuNodeDTO>> tree(
            @Parameter(description = "用户编号") @RequestParam @Positive long userId) {
        return CommonResult.success(service.tree(userId));
    }
}
