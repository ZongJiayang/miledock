package com.miledock.module.auth.controller.admin.app;

import static com.miledock.framework.common.result.CommonResult.success;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaCheckRole;
import com.miledock.framework.common.page.PageParam;
import com.miledock.framework.common.page.PageResult;
import com.miledock.framework.common.result.CommonResult;
import com.miledock.module.auth.constant.permission.AppPermissions;
import com.miledock.module.auth.controller.admin.app.vo.*;
import com.miledock.module.auth.service.app.AppService;
import com.miledock.module.user.api.role.RoleCodes;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** 应用登记管理接口。 */
@RestController
@RequestMapping("/admin-api/auth/app")
@Tag(name = "认证应用管理")
@RequiredArgsConstructor
public class AppController {
    private final AppService apps;

    @GetMapping("/page")
    @Operation(summary = "分页查询应用")
    @SaCheckPermission(AppPermissions.QUERY)
    public CommonResult<PageResult<AppRespVO>> page(@Valid PageParam query) {
        return success(apps.page(query));
    }

    @GetMapping("/get")
    @Operation(summary = "查询应用详情")
    @SaCheckPermission(AppPermissions.QUERY)
    public CommonResult<AppRespVO> get(@RequestParam long id) {
        return success(apps.get(id));
    }

    @PostMapping("/create")
    @Operation(summary = "登记应用")
    @SaCheckRole(RoleCodes.SUPER_ADMIN)
    @SaCheckPermission(AppPermissions.CREATE)
    public CommonResult<Long> create(@RequestBody @Valid AppCreateReqVO request) {
        return success(apps.create(request));
    }

    @PutMapping("/update")
    @Operation(summary = "修改应用资料")
    @SaCheckRole(RoleCodes.SUPER_ADMIN)
    @SaCheckPermission(AppPermissions.UPDATE)
    public CommonResult<Boolean> update(@RequestBody @Valid AppUpdateReqVO request) {
        apps.update(request);
        return success(true);
    }

    @PutMapping("/update-status")
    @Operation(summary = "启用或停用应用")
    @SaCheckRole(RoleCodes.SUPER_ADMIN)
    @SaCheckPermission(AppPermissions.UPDATE_STATUS)
    public CommonResult<Boolean> updateStatus(@RequestBody @Valid AppStatusReqVO request) {
        apps.updateStatus(request);
        return success(true);
    }

    @GetMapping("/login-policies")
    @Operation(summary = "查询应用登录策略")
    @SaCheckPermission(AppPermissions.QUERY)
    public CommonResult<List<AppLoginPolicyRespVO>> listLoginPolicies(@RequestParam long appId) {
        return success(apps.listLoginPolicies(appId));
    }

    @PutMapping("/login-policy")
    @Operation(summary = "保存应用登录策略")
    @SaCheckRole(RoleCodes.SUPER_ADMIN)
    @SaCheckPermission(AppPermissions.UPDATE_LOGIN_POLICY)
    public CommonResult<Boolean> saveLoginPolicy(@RequestBody @Valid AppLoginPolicyReqVO request) {
        apps.saveLoginPolicy(request);
        return success(true);
    }
}
