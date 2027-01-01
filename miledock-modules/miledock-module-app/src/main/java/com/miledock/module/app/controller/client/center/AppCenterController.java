package com.miledock.module.app.controller.client.center;

import static com.miledock.framework.common.result.CommonResult.success;

import cn.dev33.satoken.annotation.SaCheckLogin;
import com.miledock.framework.common.result.CommonResult;
import com.miledock.module.app.controller.client.center.vo.CenterAppCreateReqVO;
import com.miledock.module.app.controller.client.center.vo.CenterAppRespVO;
import com.miledock.module.app.controller.client.center.vo.CenterAppUpdateReqVO;
import com.miledock.module.app.service.center.AppCenterService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 当前平台用户的应用中心卡片接口。 */
@RestController
@RequestMapping(value = "/clientApi/appCenter", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "我的应用")
@SaCheckLogin
@RequiredArgsConstructor
public class AppCenterController {
    private final AppCenterService apps;

    /**
     * 查询当前账号的应用卡片，用于展示列表及状态统计。
     * 无查询参数和请求体。成功返回 HTTP 200 及卡片列表；未登录或无有效平台账号时返回业务码 401 或 403。
     *
     * @return 禁止浏览器缓存的应用列表响应
     */
    @GetMapping("/list")
    @Operation(summary = "列出我的应用")
    public ResponseEntity<CommonResult<List<CenterAppRespVO>>> list() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(success(apps.list()));
    }

    /**
     * 为当前账号创建应用，生成可供上传网页及配置后端服务使用的应用中心编码。
     * 成功返回 HTTP 200 及新卡片；请求非法、未登录或无有效平台账号时返回业务码 400、401 或 403。
     *
     * @param request JSON 请求体，包含应用名称、可选描述和图标
     * @return 禁止浏览器缓存的新应用卡片响应
     */
    @PostMapping("/create")
    @Operation(summary = "创建我的应用")
    public ResponseEntity<CommonResult<CenterAppRespVO>> create(@RequestBody @Valid CenterAppCreateReqVO request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(success(apps.create(request)));
    }

    /**
     * 保存当前账号应用的名称、简介和图标，供应用中心及网页入口展示。
     * 成功返回 HTTP 200 及更新后的卡片；请求非法时返回 400，未登录或账号无效时返回业务码
     * 401 或 403，应用不存在或不属于该账号时返回业务码 404。
     *
     * @param request JSON 请求体，包含应用中心编码、名称、可选简介和图标
     * @return 禁止浏览器缓存的更新后应用卡片响应
     */
    @PostMapping("/update")
    @Operation(summary = "更新我的应用资料")
    public ResponseEntity<CommonResult<CenterAppRespVO>> update(@RequestBody @Valid CenterAppUpdateReqVO request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(success(apps.update(request)));
    }
}
