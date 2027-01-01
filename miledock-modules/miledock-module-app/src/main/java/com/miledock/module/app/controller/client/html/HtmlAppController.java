package com.miledock.module.app.controller.client.html;

import static com.miledock.framework.common.result.CommonResult.success;

import cn.dev33.satoken.annotation.SaCheckLogin;
import com.miledock.framework.common.result.CommonResult;
import com.miledock.module.app.controller.client.html.vo.HtmlAppRespVO;
import com.miledock.module.app.service.html.HtmlAppService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/** 当前平台用户的私有单文件 HTML 应用。 */
@RestController
@RequestMapping(value = "/clientApi/htmlApp", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "我的 HTML 应用")
@SaCheckLogin
@RequiredArgsConstructor
public class HtmlAppController {
    private final HtmlAppService apps;

    /**
     * 上传单个网页、文件夹或压缩包。成功为 HTTP 200；未登录、参数或权限错误返回 401、400 或 403，
     * 超过应用包大小限制返回 413。
     *
     * @param files multipart 请求中的网页文件或应用包
     * @param centerCode 可选 multipart 字段，应用中心编码
     * @param name 可选 multipart 字段，应用名称，与编码成对提供
     * @return 包含已保存应用摘要的响应
     */
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "上传 HTML、文件夹或 ZIP", description = "多文件应用以 index.html 为入口")
    public ResponseEntity<CommonResult<HtmlAppRespVO>> upload(
            @RequestParam("file") List<MultipartFile> files,
            @RequestParam(required = false) String centerCode,
            @RequestParam(required = false) String name) {
        HtmlAppRespVO app = apps.upload(files, centerCode, name);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(success(app));
    }

    /**
     * 列出当前账号可运行的应用，供桌面展示。无请求体或查询参数。
     * 成功为 HTTP 200；未登录或平台账号无效时返回 401 或 403。
     *
     * @return 当前账号的应用摘要列表
     */
    @GetMapping("/list")
    @Operation(summary = "列出我的 HTML 应用，不含正文")
    public ResponseEntity<CommonResult<List<HtmlAppRespVO>>> list() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(success(apps.list()));
    }

    /**
     * 获取单个应用的最新摘要，用于确认本机缓存仍可运行。无请求体。
     * 成功为 HTTP 200；未登录或账号无效时返回 401 或 403，应用不可访问时返回 404。
     *
     * @param appCode 查询参数中的网页应用编码
     * @return 禁止浏览器缓存的应用摘要，不含正文
     */
    @GetMapping("/summary")
    @Operation(summary = "校验单个 HTML 应用并读取最新摘要")
    public ResponseEntity<CommonResult<HtmlAppRespVO>> summary(@RequestParam String appCode) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(success(apps.summary(appCode)));
    }

    /**
     * 读取应用正文及资源供沙箱运行。无请求体。
     * 成功为 HTTP 200；未登录或账号无效时返回 401 或 403，应用不可访问时返回 404。
     *
     * @param appCode 查询参数中的网页应用编码
     * @return 禁止浏览器缓存的应用正文及资源
     */
    @GetMapping("/get")
    @Operation(summary = "读取我的 HTML 应用及沙箱运行所需的正文")
    public ResponseEntity<CommonResult<HtmlAppRespVO>> get(@RequestParam String appCode) {
        // 源文仅作为 JSON 字段传给沙箱，避免浏览器把接口响应当作主站页面执行。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff").body(success(apps.get(appCode)));
    }
}
