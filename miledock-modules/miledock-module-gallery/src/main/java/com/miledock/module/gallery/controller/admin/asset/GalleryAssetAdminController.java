package com.miledock.module.gallery.controller.admin.asset;

import static com.miledock.framework.common.result.CommonResult.success;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaCheckRole;
import com.miledock.framework.common.page.PageResult;
import com.miledock.framework.common.result.CommonResult;
import com.miledock.module.gallery.constant.permission.GalleryAdminPermissions;
import com.miledock.module.gallery.controller.admin.asset.vo.GalleryAdminAssetDeleteReqVO;
import com.miledock.module.gallery.controller.admin.asset.vo.GalleryAdminAssetListReqVO;
import com.miledock.module.gallery.controller.admin.asset.vo.GalleryAdminAssetRespVO;
import com.miledock.module.gallery.controller.admin.asset.vo.GalleryAdminOwnerRespVO;
import com.miledock.module.gallery.controller.client.reference.vo.GalleryReferenceRespVO;
import com.miledock.module.gallery.service.admin.GalleryAdminService;
import com.miledock.module.user.api.role.RoleCodes;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 系统管理「素材管理」接口：跨账号查看全部素材、账号与引用信息并进行删除。 */
@RestController
@RequestMapping("/adminApi/gallery/asset")
@Tag(name = "系统管理-素材管理")
@RequiredArgsConstructor
public class GalleryAssetAdminController {
    private final GalleryAdminService adminService;

    @GetMapping("/page")
    @Operation(summary = "分页查询全部账号的素材")
    @SaCheckPermission(GalleryAdminPermissions.QUERY)
    public CommonResult<PageResult<GalleryAdminAssetRespVO>> page(@Valid GalleryAdminAssetListReqVO request) {
        return success(adminService.page(request));
    }

    @GetMapping("/owners")
    @Operation(summary = "查询拥有素材的账号列表")
    @SaCheckPermission(GalleryAdminPermissions.QUERY)
    public CommonResult<List<GalleryAdminOwnerRespVO>> owners() {
        return success(adminService.listOwners());
    }

    @GetMapping("/references")
    @Operation(summary = "查询素材的使用位置")
    @SaCheckPermission(GalleryAdminPermissions.QUERY)
    public CommonResult<List<GalleryReferenceRespVO>> references(@RequestParam long assetId) {
        return success(adminService.listReferences(assetId));
    }

    @PostMapping("/delete")
    @Operation(summary = "删除素材，被引用时拒绝并返回使用位置")
    @SaCheckRole(RoleCodes.SUPER_ADMIN)
    @SaCheckPermission(GalleryAdminPermissions.DELETE)
    public CommonResult<Boolean> delete(@RequestBody @Valid GalleryAdminAssetDeleteReqVO request) {
        adminService.delete(request.ids());
        return success(true);
    }
}
