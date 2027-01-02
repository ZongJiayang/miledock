package com.miledock.module.gallery.controller.client.asset;

import cn.dev33.satoken.annotation.SaCheckLogin;
import com.miledock.module.gallery.service.asset.GalleryAssetService;
import com.miledock.module.gallery.service.asset.GalleryFile;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

/** 图库图片内容读取：必须携带登录凭证并校验素材归属，不暴露公开静态地址。 */
@RestController
@RequestMapping("/clientApi/gallery/asset")
@Tag(name = "我的图库")
@SaCheckLogin
@RequiredArgsConstructor
public class GalleryAssetContentController {
    private final GalleryAssetService assets;

    @GetMapping("/content")
    @Operation(summary = "读取素材原图，download=true 时作为附件下载")
    public ResponseEntity<byte[]> content(@RequestParam long id,
                                          @RequestParam(defaultValue = "false") boolean download) {
        GalleryFile file = assets.loadFile(id, false);
        ContentDisposition disposition = (download ? ContentDisposition.attachment() : ContentDisposition.inline())
                .filename(file.fileName(), StandardCharsets.UTF_8).build();
        return build(file, disposition);
    }

    @GetMapping("/thumbnail")
    @Operation(summary = "读取素材缩略图")
    public ResponseEntity<byte[]> thumbnail(@RequestParam long id) {
        GalleryFile file = assets.loadFile(id, true);
        ContentDisposition disposition = ContentDisposition.inline()
                .filename(file.fileName(), StandardCharsets.UTF_8).build();
        return build(file, disposition);
    }

    private ResponseEntity<byte[]> build(GalleryFile file, ContentDisposition disposition) {
        ResponseEntity.BodyBuilder response = ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.mimeType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(CacheControl.maxAge(Duration.ofMinutes(5)).cachePrivate());
        if ("image/svg+xml".equals(file.mimeType())) {
            // SVG 以图片方式展示时禁止脚本与外部资源加载，降低恶意脚本风险。
            response.header("Content-Security-Policy",
                    "default-src 'none'; style-src 'unsafe-inline'; img-src data:; sandbox");
        }
        return response.body(file.content());
    }
}
