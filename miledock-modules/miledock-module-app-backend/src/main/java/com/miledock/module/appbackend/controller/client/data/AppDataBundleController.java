package com.miledock.module.appbackend.controller.client.data;

import static com.miledock.framework.common.result.CommonResult.success;

import cn.dev33.satoken.annotation.SaCheckLogin;
import com.miledock.framework.common.result.CommonResult;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataBundleImportReqVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataBundleImportRespVO;
import com.miledock.module.appbackend.service.data.AppDataBundleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 当前应用的数据表和接口草稿批量导入入口。 */
@RestController
@RequestMapping("/clientApi/appData/bundle")
@Tag(name = "应用数据配置导入")
@SaCheckLogin
@RequiredArgsConstructor
public class AppDataBundleController {
    private final AppDataBundleService bundles;

    /**
     * 导入配置中的数据表与接口草稿，成功返回 HTTP 200。
     * 参数错误返回 400，未登录返回 401，应用停用或无权限返回 403，数据表缺失返回 404，
     * 同名定义冲突返回 409，配置超限返回 413。
     *
     * @param request JSON 请求体，包含目标应用和待导入的配置原文
     * @return 导入或复用的数据表和接口编码
     */
    @PostMapping("/import")
    @Operation(summary = "导入 AI 生成的数据表与接口草稿")
    public ResponseEntity<CommonResult<AppDataBundleImportRespVO>> importBundle(
            @RequestBody @Valid AppDataBundleImportReqVO request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(success(bundles.importBundle(request)));
    }
}
