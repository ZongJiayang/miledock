package com.miledock.module.system.controller.admin.role;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaCheckRole;

import com.miledock.framework.common.page.PageResult;
import com.miledock.framework.common.result.CommonResult;
import com.miledock.framework.log.annotation.OperationLog;
import com.miledock.module.system.controller.admin.role.vo.RolePageReqVO;
import com.miledock.module.system.controller.admin.role.vo.RoleRespVO;
import com.miledock.module.system.controller.admin.role.vo.RoleSaveReqVO;
import com.miledock.module.system.controller.admin.role.vo.RoleStatusReqVO;
import com.miledock.module.system.service.role.RoleService;

import io.swagger.v3.oas.annotations.*;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;

import lombok.RequiredArgsConstructor;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** 角色管理接口。 */
@RestController
@RequestMapping("/admin-api/system/role")
@Tag(name = "角色管理")
@RequiredArgsConstructor
public class RoleController {
    private final RoleService service;

    @GetMapping("/get")
    @Operation(summary = "查询详情")
    @SaCheckPermission("system:role:query")
    public CommonResult<RoleRespVO> get(
            @Parameter(description = "记录编号") @RequestParam @Positive long id) {
        return CommonResult.success(service.get(id));
    }

    @PostMapping("/create")
    @Operation(summary = "新增")
    @SaCheckPermission("system:role:create")
    @SaCheckRole("super_admin")
    @OperationLog(module = "角色管理", action = "新增")
    public CommonResult<Long> create(@RequestBody @Valid RoleSaveReqVO req) {
        return CommonResult.success(service.create(req));
    }

    @PutMapping("/update")
    @Operation(summary = "编辑")
    @SaCheckPermission("system:role:update")
    @SaCheckRole("super_admin")
    @OperationLog(module = "角色管理", action = "编辑")
    public CommonResult<Boolean> update(@RequestBody @Valid RoleSaveReqVO req) {
        service.update(req);
        return CommonResult.success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除")
    @SaCheckPermission("system:role:delete")
    @SaCheckRole("super_admin")
    @OperationLog(module = "角色管理", action = "删除")
    public CommonResult<Boolean> delete(
            @Parameter(description = "记录编号") @RequestParam @Positive long id) {
        service.delete(id);
        return CommonResult.success(true);
    }

    @PutMapping("/update-status")
    @Operation(summary = "变更状态")
    @SaCheckPermission("system:role:update-status")
    @SaCheckRole("super_admin")
    @OperationLog(module = "角色管理", action = "变更状态")
    public CommonResult<Boolean> status(@RequestBody @Valid RoleStatusReqVO req) {
        service.status(req);
        return CommonResult.success(true);
    }

    @GetMapping("/page")
    @Operation(summary = "分页查询")
    @SaCheckPermission("system:role:query")
    public CommonResult<PageResult<RoleRespVO>> page(@ParameterObject @Valid RolePageReqVO req) {
        return CommonResult.success(service.page(req));
    }

    @GetMapping("/simple-list")
    @Operation(summary = "有效角色列表")
    @SaCheckPermission("system:role:query")
    public CommonResult<List<RoleRespVO>> simpleList() {
        return CommonResult.success(service.simpleList());
    }
}
