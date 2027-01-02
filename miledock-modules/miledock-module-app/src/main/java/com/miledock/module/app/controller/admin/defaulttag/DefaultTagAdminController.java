package com.miledock.module.app.controller.admin.defaulttag;

import static com.miledock.framework.common.result.CommonResult.success;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaCheckRole;
import com.miledock.framework.common.result.CommonResult;
import com.miledock.module.app.constant.permission.DefaultTagPermissions;
import com.miledock.module.app.controller.admin.defaulttag.vo.DefaultTagCreateReqVO;
import com.miledock.module.app.controller.admin.defaulttag.vo.DefaultTagDeleteReqVO;
import com.miledock.module.app.controller.admin.defaulttag.vo.DefaultTagImportReqVO;
import com.miledock.module.app.controller.admin.defaulttag.vo.DefaultTagImportRespVO;
import com.miledock.module.app.controller.admin.defaulttag.vo.DefaultTagRespVO;
import com.miledock.module.app.controller.admin.defaulttag.vo.DefaultTagUpdateReqVO;
import com.miledock.module.app.controller.admin.defaulttag.vo.DefaultTagUpdateStatusReqVO;
import com.miledock.module.app.service.defaulttag.DefaultTagService;
import com.miledock.module.user.api.role.RoleCodes;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 系统管理中的默认标签管理接口。 */
@RestController
@RequestMapping("/adminApi/app/defaultTag")
@Tag(name = "默认标签管理")
@RequiredArgsConstructor
public class DefaultTagAdminController {
    private final DefaultTagService tags;

    @GetMapping("/list")
    @Operation(summary = "查询默认标签列表")
    @SaCheckPermission(DefaultTagPermissions.QUERY)
    public CommonResult<List<DefaultTagRespVO>> list() {
        return success(tags.list());
    }

    @PostMapping("/create")
    @Operation(summary = "新增默认标签")
    @SaCheckRole(RoleCodes.SUPER_ADMIN)
    @SaCheckPermission(DefaultTagPermissions.CREATE)
    public CommonResult<DefaultTagRespVO> create(@RequestBody @Valid DefaultTagCreateReqVO request) {
        return success(tags.create(request));
    }

    @PostMapping("/update")
    @Operation(summary = "编辑默认标签")
    @SaCheckRole(RoleCodes.SUPER_ADMIN)
    @SaCheckPermission(DefaultTagPermissions.UPDATE)
    public CommonResult<Boolean> update(@RequestBody @Valid DefaultTagUpdateReqVO request) {
        tags.update(request);
        return success(true);
    }

    @PostMapping("/updateStatus")
    @Operation(summary = "启用或停用默认标签")
    @SaCheckRole(RoleCodes.SUPER_ADMIN)
    @SaCheckPermission(DefaultTagPermissions.UPDATE)
    public CommonResult<Boolean> updateStatus(@RequestBody @Valid DefaultTagUpdateStatusReqVO request) {
        tags.updateStatus(request);
        return success(true);
    }

    @PostMapping("/delete")
    @Operation(summary = "删除默认标签")
    @SaCheckRole(RoleCodes.SUPER_ADMIN)
    @SaCheckPermission(DefaultTagPermissions.DELETE)
    public CommonResult<Boolean> delete(@RequestBody @Valid DefaultTagDeleteReqVO request) {
        tags.delete(request.id());
        return success(true);
    }

    @PostMapping("/import")
    @Operation(summary = "批量导入默认标签")
    @SaCheckRole(RoleCodes.SUPER_ADMIN)
    @SaCheckPermission(DefaultTagPermissions.CREATE)
    public CommonResult<DefaultTagImportRespVO> importTags(@RequestBody @Valid DefaultTagImportReqVO request) {
        return success(tags.importTags(request));
    }
}
