package com.miledock.module.system.controller.admin.menu;

import static com.miledock.framework.common.result.CommonResult.success;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaCheckRole;
import com.miledock.framework.common.result.CommonResult;
import com.miledock.module.system.constant.permission.MenuPermissions;
import com.miledock.module.system.controller.admin.menu.vo.*;
import com.miledock.module.system.service.menu.MenuService;
import com.miledock.module.user.api.role.RoleCodes;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** 系统菜单配置管理接口。 */
@RestController
@RequestMapping("/adminApi/system/menu")
@Tag(name = "系统菜单管理")
@RequiredArgsConstructor
public class MenuController {
    private final MenuService menus;

    @GetMapping("/get")
    @Operation(summary = "查询菜单详情")
    @SaCheckPermission(MenuPermissions.QUERY)
    public CommonResult<MenuRespVO> get(@RequestParam Long id) {
        return success(menus.get(id));
    }

    @GetMapping("/tree")
    @Operation(summary = "查询完整菜单树")
    @SaCheckPermission(MenuPermissions.QUERY)
    public CommonResult<List<MenuRespVO>> tree() {
        return success(menus.tree());
    }

    @PostMapping("/create")
    @Operation(summary = "新增菜单")
    @SaCheckRole(RoleCodes.SUPER_ADMIN)
    @SaCheckPermission(MenuPermissions.CREATE)
    public CommonResult<Long> create(@RequestBody @Valid MenuCreateReqVO request) {
        return success(menus.create(request));
    }

    @PostMapping("/update")
    @Operation(summary = "编辑菜单")
    @SaCheckRole(RoleCodes.SUPER_ADMIN)
    @SaCheckPermission(MenuPermissions.UPDATE)
    public CommonResult<Boolean> update(@RequestBody @Valid MenuUpdateReqVO request) {
        menus.update(request);
        return success(true);
    }

    @PostMapping("/delete")
    @Operation(summary = "删除菜单")
    @SaCheckRole(RoleCodes.SUPER_ADMIN)
    @SaCheckPermission(MenuPermissions.DELETE)
    public CommonResult<Boolean> delete(@RequestBody @Valid MenuDeleteReqVO request) {
        menus.delete(request);
        return success(true);
    }

    @PostMapping("/updateStatus")
    @Operation(summary = "变更菜单状态")
    @SaCheckRole(RoleCodes.SUPER_ADMIN)
    @SaCheckPermission(MenuPermissions.UPDATE_STATUS)
    public CommonResult<Boolean> updateStatus(@RequestBody @Valid MenuStatusReqVO request) {
        menus.updateStatus(request);
        return success(true);
    }

    @GetMapping("/listRoleMenus")
    @Operation(summary = "查询角色菜单主键")
    @SaCheckPermission(MenuPermissions.QUERY)
    public CommonResult<List<Long>> listRoleMenus(@RequestParam Long roleId) {
        return success(menus.listRoleMenuIds(roleId));
    }

    @PostMapping("/assignRoleMenu")
    @Operation(summary = "整体替换角色菜单")
    @SaCheckRole(RoleCodes.SUPER_ADMIN)
    @SaCheckPermission(MenuPermissions.CREATE)
    public CommonResult<Boolean> assignRoleMenu(@RequestBody @Valid RoleMenuAssignReqVO request) {
        menus.assignRoleMenu(request);
        return success(true);
    }

    @GetMapping("/getUserMenuTree")
    @Operation(summary = "查询用户有效菜单树")
    @SaCheckPermission(MenuPermissions.QUERY)
    public CommonResult<List<MenuRespVO>> getUserMenuTree(@RequestParam Long userId) {
        return success(menus.treeByUserId(userId));
    }
}
