package com.miledock.module.appbackend.controller.client.data;

import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_400;
import static com.miledock.framework.common.result.CommonResult.success;

import cn.dev33.satoken.annotation.SaCheckLogin;
import com.miledock.framework.common.exception.ErrorCode;
import com.miledock.framework.common.exception.ServiceException;
import com.miledock.framework.common.result.CommonResult;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataClearRespVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataEndpointRefReqVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataEndpointsRefReqVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataEndpointsStateRespVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataEndpointsToggleReqVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataEndpointRespVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataEndpointRollbackReqVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataEndpointSaveReqVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataEndpointTestReqVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataEndpointTestRespVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataEndpointVersionRespVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataInvokeReqVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataRecordAffectRespVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataRecordCreateReqVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataRecordCreateRespVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataRecordDeleteReqVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataRecordPreviewReqVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataRecordPreviewRespVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataRecordUpdateReqVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataTableClearReqVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataTableImportReqVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataTableRespVO;
import com.miledock.module.appbackend.service.data.AppDataEndpointService;
import com.miledock.module.appbackend.service.data.AppDataInvokeService;
import com.miledock.module.appbackend.service.data.AppDataPreviewService;
import com.miledock.module.appbackend.service.data.AppDataTableService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

import java.util.List;

/** 应用后端数据服务接口：虚拟表管理、接口配置与 HTML 应用调用。 */
@RestController
@RequestMapping("/clientApi/appData")
@Tag(name = "应用后端数据服务")
@SaCheckLogin
@RequiredArgsConstructor
public class AppDataController {
    private final AppDataTableService tableService;
    private final AppDataEndpointService endpointService;
    private final AppDataPreviewService previewService;
    private final AppDataInvokeService invokeService;

    // ==================== 虚拟表管理 ====================

    @GetMapping("/table/list")
    @Operation(summary = "查询应用虚拟表列表")
    public ResponseEntity<CommonResult<List<AppDataTableRespVO>>> tableList(@RequestParam String centerCode) {
        return privateResponse(tableService.list(centerCode));
    }

    @GetMapping("/table/get")
    @Operation(summary = "查询单张虚拟表的 Schema、索引与统计")
    public ResponseEntity<CommonResult<AppDataTableRespVO>> tableGet(
            @RequestParam String centerCode, @RequestParam String tableCode) {
        return privateResponse(tableService.get(centerCode, tableCode));
    }

    @PostMapping("/table/importSchema")
    @Operation(summary = "导入或更新虚拟表 Schema")
    public ResponseEntity<CommonResult<AppDataTableRespVO>> importSchema(
            @RequestBody @Valid AppDataTableImportReqVO request) {
        return privateResponse(tableService.importSchema(request));
    }

    @PostMapping("/table/clearTest")
    @Operation(summary = "清空指定虚拟表的 TEST 数据")
    public ResponseEntity<CommonResult<AppDataClearRespVO>> clearTest(
            @RequestBody @Valid AppDataTableClearReqVO request) {
        int cleared = tableService.clearTest(request.centerCode(), request.tableCode());
        return privateResponse(new AppDataClearRespVO(cleared));
    }

    @GetMapping("/record/preview")
    @Operation(summary = "分页预览指定环境下的数据记录")
    public ResponseEntity<CommonResult<AppDataRecordPreviewRespVO>> recordPreview(
            @Valid AppDataRecordPreviewReqVO request) {
        return privateResponse(previewService.preview(request.centerCode(), request.tableCode(), request.env(),
                request.page(), request.pageSize()));
    }

    @PostMapping("/record/create")
    @Operation(summary = "在预览页新增数据记录")
    public ResponseEntity<CommonResult<AppDataRecordCreateRespVO>> recordCreate(
            @RequestBody @Valid AppDataRecordCreateReqVO request) {
        return privateResponse(previewService.create(request));
    }

    @PostMapping("/record/update")
    @Operation(summary = "在预览页编辑数据记录")
    public ResponseEntity<CommonResult<AppDataRecordAffectRespVO>> recordUpdate(
            @RequestBody @Valid AppDataRecordUpdateReqVO request) {
        return privateResponse(previewService.update(request));
    }

    @PostMapping("/record/delete")
    @Operation(summary = "在预览页删除数据记录")
    public ResponseEntity<CommonResult<AppDataRecordAffectRespVO>> recordDelete(
            @RequestBody @Valid AppDataRecordDeleteReqVO request) {
        return privateResponse(previewService.delete(request));
    }

    // ==================== 接口配置管理 ====================

    @GetMapping("/endpoint/list")
    @Operation(summary = "查询接口列表和发布状态")
    public ResponseEntity<CommonResult<List<AppDataEndpointRespVO>>> endpointList(@RequestParam String centerCode) {
        return privateResponse(endpointService.list(centerCode));
    }

    @GetMapping("/endpoint/get")
    @Operation(summary = "查询接口草稿及当前发布信息")
    public ResponseEntity<CommonResult<AppDataEndpointRespVO>> endpointGet(
            @RequestParam String centerCode, @RequestParam String endpointCode) {
        return privateResponse(endpointService.get(centerCode, endpointCode));
    }

    /**
     * 保存当前应用的接口草稿，供调试或后续发布。成功返回 HTTP 200，参数或配置非法时返回 400，
     * 未登录或无权访问时返回 401 或 403，关联数据表不存在时返回 404。
     *
     * @param request JSON 请求体，包含应用、接口、数据表、操作类型和草稿配置
     * @param validation Spring MVC 对请求体的校验结果
     * @return 保存后的接口草稿及当前发布信息
     * @throws ServiceException 请求参数、草稿配置或应用访问校验失败
     */
    @PostMapping("/endpoint/save")
    @Operation(summary = "保存接口草稿")
    public ResponseEntity<CommonResult<AppDataEndpointRespVO>> endpointSave(
            @RequestBody @Valid AppDataEndpointSaveReqVO request, BindingResult validation) {
        if (validation.hasErrors()) {
            // 只返回约束定义中的提示，不返回提交的字段值。
            String message = validation.getAllErrors().getFirst().getDefaultMessage();
            throw new ServiceException(new ErrorCode(HTTP_400.code(), message));
        }
        return privateResponse(endpointService.save(request));
    }

    @PostMapping("/endpoint/test")
    @Operation(summary = "使用 TEST 环境执行接口草稿")
    public ResponseEntity<CommonResult<AppDataEndpointTestRespVO>> endpointTest(
            @RequestBody @Valid AppDataEndpointTestReqVO request) {
        return privateResponse(endpointService.test(request));
    }

    @PostMapping("/endpoint/publish")
    @Operation(summary = "校验并发布接口草稿")
    public ResponseEntity<CommonResult<AppDataEndpointRespVO>> endpointPublish(
            @RequestBody @Valid AppDataEndpointRefReqVO request) {
        return privateResponse(endpointService.publish(request.centerCode(), request.endpointCode()));
    }

    @GetMapping("/endpoint/versions")
    @Operation(summary = "查询接口发布历史")
    public ResponseEntity<CommonResult<List<AppDataEndpointVersionRespVO>>> endpointVersions(
            @RequestParam String centerCode, @RequestParam String endpointCode) {
        return privateResponse(endpointService.versions(centerCode, endpointCode));
    }

    @PostMapping("/endpoint/rollback")
    @Operation(summary = "基于历史版本创建新的发布版本")
    public ResponseEntity<CommonResult<AppDataEndpointRespVO>> endpointRollback(
            @RequestBody @Valid AppDataEndpointRollbackReqVO request) {
        return privateResponse(endpointService.rollback(request));
    }

    @PostMapping("/endpoint/disable")
    @Operation(summary = "禁用接口")
    public ResponseEntity<CommonResult<AppDataEndpointRespVO>> endpointDisable(
            @RequestBody @Valid AppDataEndpointRefReqVO request) {
        return privateResponse(endpointService.disable(request.centerCode(), request.endpointCode()));
    }

    @GetMapping("/endpoint/state")
    @Operation(summary = "查询接口调用总开关状态与计数")
    public ResponseEntity<CommonResult<AppDataEndpointsStateRespVO>> endpointState(
            @RequestParam String centerCode) {
        return privateResponse(endpointService.state(centerCode));
    }

    @PostMapping("/endpoint/enableAll")
    @Operation(summary = "一键发布未发布草稿并启用全部接口调用")
    public ResponseEntity<CommonResult<AppDataEndpointsStateRespVO>> endpointEnableAll(
            @RequestBody @Valid AppDataEndpointsRefReqVO request) {
        return privateResponse(endpointService.enableAll(request.centerCode()));
    }

    @PostMapping("/endpoint/toggleAll")
    @Operation(summary = "切换接口调用总开关")
    public ResponseEntity<CommonResult<AppDataEndpointsStateRespVO>> endpointToggleAll(
            @RequestBody @Valid AppDataEndpointsToggleReqVO request) {
        return privateResponse(endpointService.toggle(request.centerCode(), request.enabled()));
    }

    // ==================== HTML 应用调用 ====================

    @PostMapping("/invoke")
    @Operation(summary = "执行已发布接口，环境固定 PROD")
    public ResponseEntity<CommonResult<JsonNode>> invoke(@RequestBody @Valid AppDataInvokeReqVO request) {
        return privateResponse(invokeService.invoke(request));
    }

    private <T> ResponseEntity<CommonResult<T>> privateResponse(T value) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(success(value));
    }
}
