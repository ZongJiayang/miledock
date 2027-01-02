package com.miledock.module.gallery.controller.client.reference;

import static com.miledock.framework.common.result.CommonResult.success;

import cn.dev33.satoken.annotation.SaCheckLogin;
import com.miledock.framework.common.result.CommonResult;
import com.miledock.module.gallery.api.GalleryReferenceApi;
import com.miledock.module.gallery.controller.client.reference.vo.GalleryReferenceBindReqVO;
import com.miledock.module.gallery.controller.client.reference.vo.GalleryReferenceRespVO;
import com.miledock.module.gallery.controller.client.reference.vo.GalleryReferenceUnbindReqVO;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 素材引用记录接口：登记、解除和查看素材在业务中的使用位置。 */
@RestController
@RequestMapping(value = "/clientApi/gallery/reference", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "我的图库")
@SaCheckLogin
@RequiredArgsConstructor
public class GalleryReferenceController {
    private final GalleryReferenceApi references;

    @GetMapping("/listByAsset")
    @Operation(summary = "查询素材被哪些业务使用")
    public ResponseEntity<CommonResult<List<GalleryReferenceRespVO>>> listByAsset(@RequestParam long assetId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(success(references.listByAsset(assetId)));
    }

    @PostMapping("/bind")
    @Operation(summary = "登记素材引用，同一业务位置会替换原引用")
    public ResponseEntity<CommonResult<GalleryReferenceRespVO>> bind(
            @RequestBody @Valid GalleryReferenceBindReqVO request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(success(references.bind(request)));
    }

    @PostMapping("/unbind")
    @Operation(summary = "解除指定业务位置的素材引用")
    public ResponseEntity<CommonResult<Boolean>> unbind(@RequestBody @Valid GalleryReferenceUnbindReqVO request) {
        references.unbind(request);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(success(true));
    }
}
