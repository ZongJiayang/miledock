package com.miledock.module.app.controller.client.defaulttag;

import static com.miledock.framework.common.result.CommonResult.success;

import com.miledock.framework.common.result.CommonResult;
import com.miledock.module.app.controller.admin.defaulttag.vo.DefaultTagRespVO;
import com.miledock.module.app.service.defaulttag.DefaultTagService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 默认标签公开查询：首次进入桌面（含未登录与游客）时用于生成初始标签。 */
@RestController
@RequestMapping(value = "/clientApi/defaultTag", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "默认标签")
@RequiredArgsConstructor
public class DefaultTagClientController {
    private final DefaultTagService tags;

    @GetMapping("/list")
    @Operation(summary = "查询已启用的默认标签列表")
    public ResponseEntity<CommonResult<List<DefaultTagRespVO>>> list() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(success(tags.listEnabled()));
    }
}
