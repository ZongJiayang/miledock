package com.miledock.module.system.controller.admin.operationlog;

import static com.miledock.framework.common.result.CommonResult.success;

import cn.dev33.satoken.annotation.SaCheckPermission;

import com.miledock.framework.common.page.PageParam;
import com.miledock.framework.common.page.PageResult;
import com.miledock.framework.common.result.CommonResult;
import com.miledock.module.system.constant.permission.OperationLogPermissions;
import com.miledock.module.system.controller.admin.operationlog.vo.OperationLogRespVO;
import com.miledock.module.system.service.operationlog.OperationLogService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;

import lombok.RequiredArgsConstructor;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.*;

/** 操作日志接口。 */
@RestController
@RequestMapping("/admin-api/system/operation-log")
@Tag(name = "操作日志")
@RequiredArgsConstructor
public class OperationLogController {
    private final OperationLogService operationLogService;

    @GetMapping("/page")
    @Operation(summary = "查询操作日志")
    @SaCheckPermission(OperationLogPermissions.QUERY)
    public CommonResult<PageResult<OperationLogRespVO>> page(
            @ParameterObject @Valid PageParam req) {
        return success(operationLogService.page(req));
    }
}
