package com.miledock.module.system.controller.admin.role;

import static com.miledock.framework.common.result.CommonResult.success;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaCheckRole;
import com.miledock.framework.common.page.PageResult;
import com.miledock.framework.common.result.CommonResult;
import com.miledock.module.system.constant.permission.RolePermissions;
import com.miledock.module.system.controller.admin.role.vo.*;
import com.miledock.module.system.service.role.RoleService;
import com.miledock.module.user.api.role.RoleCodes;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** 系统角色管理接口。 */
@RestController
@RequestMapping("/adminApi/system/role")
@Tag(name = "系统角色管理")
@RequiredArgsConstructor
public class RoleController {
    private final RoleService roles;

    @GetMapping("/page")
    @Operation(summary = "分页查询角色")
    @SaCheckPermission(RolePermissions.QUERY)
    public CommonResult<PageResult<RoleRespVO>> page(@Valid RolePageReqVO query) {
        return success(roles.page(query));
    }

    @GetMapping("/get")
    @Operation(summary = "查询角色详情")
    @SaCheckPermission(RolePermissions.QUERY)
    public CommonResult<RoleRespVO> get(@RequestParam Long id) {
        return success(roles.get(id));
    }

    @GetMapping("/simpleList")
    @Operation(summary = "查询启用角色列表")
    @SaCheckPermission(RolePermissions.QUERY)
    public CommonResult<List<RoleRespVO>> simpleList() {
        return success(roles.simpleList());
    }

    @PostMapping("/create")
    @Operation(summary = "新增角色")
    @SaCheckRole(RoleCodes.SUPER_ADMIN)
    @SaCheckPermission(RolePermissions.CREATE)
    public CommonResult<Long> create(@RequestBody @Valid RoleCreateReqVO request) {
        return success(roles.create(request));
    }

    @PostMapping("/update")
    @Operation(summary = "编辑角色")
    @SaCheckRole(RoleCodes.SUPER_ADMIN)
    @SaCheckPermission(RolePermissions.UPDATE)
    public CommonResult<Boolean> update(@RequestBody @Valid RoleUpdateReqVO request) {
        roles.update(request);
        return success(true);
    }

    @PostMapping("/delete")
    @Operation(summary = "删除角色")
    @SaCheckRole(RoleCodes.SUPER_ADMIN)
    @SaCheckPermission(RolePermissions.DELETE)
    public CommonResult<Boolean> delete(@RequestBody @Valid RoleDeleteReqVO request) {
        roles.delete(request);
        return success(true);
    }

    @PostMapping("/updateStatus")
    @Operation(summary = "变更角色状态")
    @SaCheckRole(RoleCodes.SUPER_ADMIN)
    @SaCheckPermission(RolePermissions.UPDATE_STATUS)
    public CommonResult<Boolean> updateStatus(@RequestBody @Valid RoleStatusReqVO request) {
        roles.updateStatus(request);
        return success(true);
    }
}
