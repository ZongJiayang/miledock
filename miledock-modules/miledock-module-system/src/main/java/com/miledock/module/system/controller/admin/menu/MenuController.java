package com.miledock.module.system.controller.admin.menu;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaCheckRole;

import com.miledock.framework.common.result.CommonResult;
import com.miledock.framework.log.annotation.OperationLog;
import com.miledock.module.system.api.permission.dto.MenuNodeDTO;
import com.miledock.module.system.controller.admin.menu.vo.MenuRespVO;
import com.miledock.module.system.controller.admin.menu.vo.MenuSaveReqVO;
import com.miledock.module.system.controller.admin.menu.vo.MenuStatusReqVO;
import com.miledock.module.system.service.menu.MenuService;

import io.swagger.v3.oas.annotations.*;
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
    private final MenuService service;

    @GetMapping("/get")
    @Operation(summary = "查询详情")
    @SaCheckPermission("system:menu:query")
    public CommonResult<MenuRespVO> get(
            @Parameter(description = "记录编号") @RequestParam @Positive long id) {
        return CommonResult.success(service.get(id));
    }

    @PostMapping("/create")
    @Operation(summary = "新增")
    @SaCheckPermission("system:menu:create")
    @SaCheckRole("super_admin")
    @OperationLog(module = "菜单管理", action = "新增")
    public CommonResult<Long> create(@RequestBody @Valid MenuSaveReqVO req) {
        return CommonResult.success(service.create(req));
    }

    @PutMapping("/update")
    @Operation(summary = "编辑")
    @SaCheckPermission("system:menu:update")
    @SaCheckRole("super_admin")
    @OperationLog(module = "菜单管理", action = "编辑")
    public CommonResult<Boolean> update(@RequestBody @Valid MenuSaveReqVO req) {
        service.update(req);
        return CommonResult.success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除")
    @SaCheckPermission("system:menu:delete")
    @SaCheckRole("super_admin")
    @OperationLog(module = "菜单管理", action = "删除")
    public CommonResult<Boolean> delete(
            @Parameter(description = "记录编号") @RequestParam @Positive long id) {
        service.delete(id);
        return CommonResult.success(true);
    }

    @PutMapping("/update-status")
    @Operation(summary = "变更状态")
    @SaCheckPermission("system:menu:update-status")
    @SaCheckRole("super_admin")
    @OperationLog(module = "菜单管理", action = "变更状态")
    public CommonResult<Boolean> status(@RequestBody @Valid MenuStatusReqVO req) {
        service.status(req);
        return CommonResult.success(true);
    }

    @GetMapping("/tree")
    @Operation(summary = "完整菜单树")
    @SaCheckPermission("system:menu:query")
    public CommonResult<List<MenuNodeDTO>> tree() {
        return CommonResult.success(service.tree());
    }
}
