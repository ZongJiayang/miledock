package com.miledock.module.system.controller.admin.role;

import static com.miledock.framework.common.result.CommonResult.success;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaCheckRole;

import com.miledock.framework.common.page.PageResult;
import com.miledock.framework.common.result.CommonResult;
import com.miledock.module.system.constant.permission.RolePermissions;
import com.miledock.module.system.controller.admin.role.vo.RolePageReqVO;
import com.miledock.module.system.controller.admin.role.vo.RoleRespVO;
import com.miledock.module.system.controller.admin.role.vo.RoleSaveReqVO;
import com.miledock.module.system.controller.admin.role.vo.RoleStatusReqVO;
import com.miledock.module.system.service.role.RoleService;
import com.miledock.module.user.api.role.RoleCodes;

import io.swagger.v3.oas.annotations.Operation;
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
    private final RoleService roleService;

    @GetMapping("/get")
    @Operation(summary = "查询角色详情")
    @SaCheckPermission(RolePermissions.QUERY)
    public CommonResult<RoleRespVO> get(@RequestParam @Positive long id) {
        return success(roleService.get(id));
    }

    @PostMapping("/create")
    @Operation(summary = "新增角色")
    @SaCheckPermission(RolePermissions.CREATE)
    @SaCheckRole(RoleCodes.SUPER_ADMIN)
    public CommonResult<Long> create(@RequestBody @Valid RoleSaveReqVO req) {
        return success(roleService.create(req));
    }

    @PutMapping("/update")
    @Operation(summary = "修改角色")
    @SaCheckPermission(RolePermissions.UPDATE)
    @SaCheckRole(RoleCodes.SUPER_ADMIN)
    public CommonResult<Boolean> update(@RequestBody @Valid RoleSaveReqVO req) {
        roleService.update(req);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除角色")
    @SaCheckPermission(RolePermissions.DELETE)
    @SaCheckRole(RoleCodes.SUPER_ADMIN)
    public CommonResult<Boolean> delete(@RequestParam @Positive long id) {
        roleService.delete(id);
        return success(true);
    }

    @PutMapping("/update-status")
    @Operation(summary = "修改角色状态")
    @SaCheckPermission(RolePermissions.UPDATE_STATUS)
    @SaCheckRole(RoleCodes.SUPER_ADMIN)
    public CommonResult<Boolean> status(@RequestBody @Valid RoleStatusReqVO req) {
        roleService.status(req);
        return success(true);
    }

    @GetMapping("/page")
    @Operation(summary = "分页查询角色")
    @SaCheckPermission(RolePermissions.QUERY)
    public CommonResult<PageResult<RoleRespVO>> page(@ParameterObject @Valid RolePageReqVO req) {
        return success(roleService.page(req));
    }

    @GetMapping("/simple-list")
    @Operation(summary = "有效角色列表")
    @SaCheckPermission(RolePermissions.QUERY)
    public CommonResult<List<RoleRespVO>> simpleList() {
        return success(roleService.simpleList());
    }
}
