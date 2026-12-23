package com.miledock.module.user.controller.client.profile;

import static com.miledock.framework.common.result.CommonResult.success;

import cn.dev33.satoken.annotation.SaCheckLogin;

import com.miledock.framework.common.result.CommonResult;
import com.miledock.framework.log.annotation.OperationLog;
import com.miledock.module.user.controller.client.profile.vo.PasswordUpdateReqVO;
import com.miledock.module.user.controller.client.profile.vo.ProfileRespVO;
import com.miledock.module.user.controller.client.profile.vo.ProfileUpdateReqVO;
import com.miledock.module.user.service.user.UserService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;

import lombok.RequiredArgsConstructor;

import org.springframework.web.bind.annotation.*;

/** 个人中心接口。 */
@RestController
@RequestMapping("/client-api/user/profile")
@Tag(name = "个人中心")
@RequiredArgsConstructor
public class ProfileController {
    private final UserService userService;

    @GetMapping("/get")
    @Operation(summary = "本人资料")
    @SaCheckLogin
    public CommonResult<ProfileRespVO> profile() {
        return success(userService.profile());
    }

    @PutMapping("/update")
    @Operation(summary = "修改资料")
    @SaCheckLogin
    @OperationLog
    public CommonResult<Boolean> edit(@RequestBody @Valid ProfileUpdateReqVO req) {
        userService.edit(req);
        return success(true);
    }

    @PutMapping("/update-password")
    @Operation(summary = "修改密码")
    @SaCheckLogin
    @OperationLog
    public CommonResult<Boolean> password(@RequestBody @Valid PasswordUpdateReqVO req) {
        userService.password(req);
        return success(true);
    }
}
