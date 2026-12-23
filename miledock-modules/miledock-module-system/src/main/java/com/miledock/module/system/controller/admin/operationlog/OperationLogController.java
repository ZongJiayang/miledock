package com.miledock.module.system.controller.admin.operationlog;

import cn.dev33.satoken.annotation.SaCheckPermission;

import com.miledock.framework.common.page.PageParam;
import com.miledock.framework.common.page.PageResult;
import com.miledock.framework.common.result.CommonResult;
import com.miledock.module.system.controller.admin.operationlog.vo.OperationLogRespVO;
import com.miledock.module.system.service.operationlog.OperationLogService;

import io.swagger.v3.oas.annotations.*;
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
    private final OperationLogService service;

    @GetMapping("/page")
    @Operation(summary = "查询操作日志")
    @SaCheckPermission("system:operation-log:query")
    public CommonResult<PageResult<OperationLogRespVO>> page(
            @ParameterObject @Valid PageParam req) {
        return CommonResult.success(service.page(req));
    }
}
