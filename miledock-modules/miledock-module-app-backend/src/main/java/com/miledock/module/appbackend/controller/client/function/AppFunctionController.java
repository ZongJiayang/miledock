package com.miledock.module.appbackend.controller.client.function;

import static com.miledock.framework.common.result.CommonResult.success;

import cn.dev33.satoken.annotation.SaCheckLogin;
import com.miledock.framework.common.result.CommonResult;
import com.miledock.module.appbackend.controller.client.function.vo.FunctionCreateReqVO;
import com.miledock.module.appbackend.controller.client.function.vo.FunctionRespVO;
import com.miledock.module.appbackend.controller.client.function.vo.FunctionSaveReqVO;
import com.miledock.module.appbackend.controller.client.function.vo.FunctionTestReqVO;
import com.miledock.module.appbackend.controller.client.function.vo.FunctionTestRespVO;
import com.miledock.module.appbackend.service.function.AppFunctionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 应用所有者的 JavaScript 函数管理与调试接口。 */
@RestController
@RequestMapping("/clientApi/appFunction")
@Tag(name = "应用后端服务")
@SaCheckLogin
@RequiredArgsConstructor
public class AppFunctionController {
    private final AppFunctionService functions;

    @GetMapping("/list")
    @Operation(summary = "列出当前应用的函数")
    public ResponseEntity<CommonResult<List<FunctionRespVO>>> list(@RequestParam String centerCode) {
        return privateResponse(functions.list(centerCode));
    }

    @GetMapping("/get")
    @Operation(summary = "读取函数草稿")
    public ResponseEntity<CommonResult<FunctionRespVO>> get(
            @RequestParam String centerCode, @RequestParam String functionCode) {
        return privateResponse(functions.get(centerCode, functionCode));
    }

    @PostMapping("/create")
    @Operation(summary = "创建 JavaScript 函数")
    public ResponseEntity<CommonResult<FunctionRespVO>> create(@RequestBody @Valid FunctionCreateReqVO request) {
        return privateResponse(functions.create(request));
    }

    @PostMapping("/save")
    @Operation(summary = "保存函数草稿")
    public ResponseEntity<CommonResult<FunctionRespVO>> save(@RequestBody @Valid FunctionSaveReqVO request) {
        return privateResponse(functions.save(request));
    }

    @PostMapping("/test")
    @Operation(summary = "测试已保存的函数草稿")
    public ResponseEntity<CommonResult<FunctionTestRespVO>> test(@RequestBody @Valid FunctionTestReqVO request) {
        return privateResponse(functions.test(request));
    }

    private <T> ResponseEntity<CommonResult<T>> privateResponse(T value) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(success(value));
    }
}
