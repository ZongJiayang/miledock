package com.miledock.module.gallery.controller.client.asset;

import static com.miledock.framework.common.result.CommonResult.success;

import cn.dev33.satoken.annotation.SaCheckLogin;
import com.miledock.framework.common.page.PageResult;
import com.miledock.framework.common.result.CommonResult;
import com.miledock.module.gallery.controller.client.asset.vo.GalleryAssetDeleteReqVO;
import com.miledock.module.gallery.controller.client.asset.vo.GalleryAssetListReqVO;
import com.miledock.module.gallery.controller.client.asset.vo.GalleryAssetRespVO;
import com.miledock.module.gallery.controller.client.asset.vo.GalleryAssetUpdateReqVO;
import com.miledock.module.gallery.service.asset.GalleryAssetService;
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
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/** 当前账号的图库素材管理接口：上传、检索、编辑与删除保护。 */
@RestController
@RequestMapping(value = "/clientApi/gallery/asset", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "我的图库")
@SaCheckLogin
@RequiredArgsConstructor
public class GalleryAssetController {
    private final GalleryAssetService assets;

    @GetMapping("/list")
    @Operation(summary = "查询图库素材列表")
    public ResponseEntity<CommonResult<PageResult<GalleryAssetRespVO>>> list(@Valid GalleryAssetListReqVO request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(success(assets.list(request)));
    }

    @GetMapping("/get")
    @Operation(summary = "查询单张素材详情")
    public ResponseEntity<CommonResult<GalleryAssetRespVO>> get(@RequestParam long id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(success(assets.get(id)));
    }

    /**
     * 批量上传图片：files 与 thumbnails 可选按相同顺序一一对应，
     * 未提供缩略图时缩略图接口回退读取原图。
     */
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "批量上传图片")
    public ResponseEntity<CommonResult<List<GalleryAssetRespVO>>> upload(
            @RequestParam("files") List<MultipartFile> files,
            @RequestParam(value = "thumbnails", required = false) List<MultipartFile> thumbnails,
            @RequestParam(value = "categoryCodes", required = false) List<String> categoryCodes,
            @RequestParam(value = "folderId", required = false) Long folderId,
            @RequestParam(value = "sourceAssetId", required = false) Long sourceAssetId) {
        List<GalleryAssetRespVO> uploaded = assets.upload(files, thumbnails, categoryCodes, folderId, sourceAssetId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(success(uploaded));
    }

    @PostMapping("/update")
    @Operation(summary = "修改素材名称、分类与所属文件夹")
    public ResponseEntity<CommonResult<GalleryAssetRespVO>> update(
            @RequestBody @Valid GalleryAssetUpdateReqVO request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(success(assets.update(request)));
    }

    @PostMapping("/delete")
    @Operation(summary = "批量删除素材，被引用的素材不可删除")
    public ResponseEntity<CommonResult<Boolean>> delete(@RequestBody @Valid GalleryAssetDeleteReqVO request) {
        assets.delete(request.ids());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(success(true));
    }
}
