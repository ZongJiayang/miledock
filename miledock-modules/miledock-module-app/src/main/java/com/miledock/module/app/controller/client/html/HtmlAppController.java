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

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "上传 HTML、文件夹或 ZIP", description = "多文件应用以 index.html 为入口")
    public ResponseEntity<CommonResult<HtmlAppRespVO>> upload(
            @RequestParam("file") List<MultipartFile> files,
            @RequestParam(required = false) String centerCode,
            @RequestParam(required = false) String name) {
        HtmlAppRespVO app = apps.upload(files, centerCode, name);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(success(app));
    }

    @GetMapping("/list")
    @Operation(summary = "列出我的 HTML 应用，不含正文")
    public ResponseEntity<CommonResult<List<HtmlAppRespVO>>> list() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(success(apps.list()));
    }

    @GetMapping("/get")
    @Operation(summary = "读取我的 HTML 应用及沙箱运行所需的正文")
    public ResponseEntity<CommonResult<HtmlAppRespVO>> get(@RequestParam String appCode) {
        // 源文仅作为 JSON 字段传给沙箱，避免浏览器把接口响应当作主站页面执行。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff").body(success(apps.get(appCode)));
    }
}
