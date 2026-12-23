package com.miledock.module.system.controller.admin.menu;

import static com.miledock.framework.common.result.CommonResult.success;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaCheckRole;

import com.miledock.framework.common.result.CommonResult;
import com.miledock.module.system.api.permission.dto.MenuNodeDTO;
import com.miledock.module.system.constant.permission.MenuPermissions;
import com.miledock.module.system.controller.admin.menu.vo.MenuRespVO;
import com.miledock.module.system.controller.admin.menu.vo.MenuSaveReqVO;
import com.miledock.module.system.controller.admin.menu.vo.MenuStatusReqVO;
import com.miledock.module.system.service.menu.MenuService;
import com.miledock.module.user.api.role.RoleCodes;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;

import lombok.RequiredArgsConstructor;

import org.springframework.web.bind.annotation.*;

import java.util.List;

/** 菜单管理接口。 */
@RestController
@RequestMapping("/admin-api/system/menu")
@Tag(name = "菜单管理")
@RequiredArgsConstructor
public class MenuController {
    private final MenuService menuService;

    @GetMapping("/get")
    @Operation(summary = "查询菜单详情")
    @SaCheckPermission(MenuPermissions.QUERY)
    public CommonResult<MenuRespVO> get(@RequestParam @Positive long id) {
        return success(menuService.get(id));
    }

    @PostMapping("/create")
    @Operation(summary = "新增菜单")
    @SaCheckPermission(MenuPermissions.CREATE)
    @SaCheckRole(RoleCodes.SUPER_ADMIN)
    public CommonResult<Long> create(@RequestBody @Valid MenuSaveReqVO req) {
        return success(menuService.create(req));
    }

    @PutMapping("/update")
    @Operation(summary = "修改菜单")
    @SaCheckPermission(MenuPermissions.UPDATE)
    @SaCheckRole(RoleCodes.SUPER_ADMIN)
    public CommonResult<Boolean> update(@RequestBody @Valid MenuSaveReqVO req) {
        menuService.update(req);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除菜单")
    @SaCheckPermission(MenuPermissions.DELETE)
    @SaCheckRole(RoleCodes.SUPER_ADMIN)
    public CommonResult<Boolean> delete(@RequestParam @Positive long id) {
        menuService.delete(id);
        return success(true);
    }

    @PutMapping("/update-status")
    @Operation(summary = "修改菜单状态")
    @SaCheckPermission(MenuPermissions.UPDATE_STATUS)
    @SaCheckRole(RoleCodes.SUPER_ADMIN)
    public CommonResult<Boolean> status(@RequestBody @Valid MenuStatusReqVO req) {
        menuService.status(req);
        return success(true);
    }

    @GetMapping("/tree")
    @Operation(summary = "完整菜单树")
    @SaCheckPermission(MenuPermissions.QUERY)
    public CommonResult<List<MenuNodeDTO>> tree() {
        return success(menuService.tree());
    }
}
