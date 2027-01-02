package com.miledock.module.gallery.controller.client.folder;

import static com.miledock.framework.common.result.CommonResult.success;

import cn.dev33.satoken.annotation.SaCheckLogin;
import com.miledock.framework.common.result.CommonResult;
import com.miledock.module.gallery.controller.client.folder.vo.GalleryFolderCreateReqVO;
import com.miledock.module.gallery.controller.client.folder.vo.GalleryFolderDeleteReqVO;
import com.miledock.module.gallery.controller.client.folder.vo.GalleryFolderRespVO;
import com.miledock.module.gallery.controller.client.folder.vo.GalleryFolderUpdateReqVO;
import com.miledock.module.gallery.service.folder.GalleryFolderService;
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

/** 图库文件夹管理接口。 */
@RestController
@RequestMapping(value = "/clientApi/gallery/folder", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "我的图库")
@SaCheckLogin
@RequiredArgsConstructor
public class GalleryFolderController {
    private final GalleryFolderService folders;

    @GetMapping("/list")
    @Operation(summary = "查询图库文件夹及素材数量")
    public ResponseEntity<CommonResult<List<GalleryFolderRespVO>>> list() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(success(folders.list()));
    }

    @PostMapping("/create")
    @Operation(summary = "新建图库文件夹")
    public ResponseEntity<CommonResult<GalleryFolderRespVO>> create(
            @RequestBody @Valid GalleryFolderCreateReqVO request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(success(folders.create(request)));
    }

    @PostMapping("/update")
    @Operation(summary = "编辑图库文件夹")
    public ResponseEntity<CommonResult<Boolean>> update(@RequestBody @Valid GalleryFolderUpdateReqVO request) {
        folders.update(request);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(success(true));
    }

    @PostMapping("/delete")
    @Operation(summary = "删除图库文件夹，素材仅移出文件夹")
    public ResponseEntity<CommonResult<Boolean>> delete(@RequestBody @Valid GalleryFolderDeleteReqVO request) {
        folders.delete(request.id());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(success(true));
    }
}
