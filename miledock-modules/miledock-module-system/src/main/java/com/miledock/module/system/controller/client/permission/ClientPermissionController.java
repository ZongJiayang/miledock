package com.miledock.module.system.controller.client.permission;

import static com.miledock.framework.common.result.CommonResult.success;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.stp.StpUtil;
import com.miledock.framework.common.result.CommonResult;
import com.miledock.module.system.controller.admin.permission.vo.UserPermissionRespVO;
import com.miledock.module.system.service.permission.PermissionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 当前登录用户的有效角色与权限。平台会话按 sys_user 主键解析，查不到时按统一账号回退。 */
@RestController
@RequestMapping("/clientApi/system/permission")
@Tag(name = "当前用户权限")
@RequiredArgsConstructor
public class ClientPermissionController {
    private final PermissionService permissions;

    @GetMapping("/getPermissionInfo")
    @Operation(summary = "查询当前用户有效角色与权限")
    @SaCheckLogin
    public CommonResult<UserPermissionRespVO> getPermissionInfo() {
        long userId = StpUtil.getLoginIdAsLong();
        if (userId <= 0 || !permissions.isEnabledLogin(userId)) {
            return success(new UserPermissionRespVO(userId, java.util.List.of(), java.util.List.of()));
        }
        return success(new UserPermissionRespVO(userId,
                permissions.listRoleCodesByLoginId(userId),
                permissions.listPermissionCodesByLoginId(userId)));
    }
}
