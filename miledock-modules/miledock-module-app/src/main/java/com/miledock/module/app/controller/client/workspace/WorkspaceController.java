package com.miledock.module.app.controller.client.workspace;

import static com.miledock.framework.common.result.CommonResult.success;

import cn.dev33.satoken.annotation.SaCheckLogin;
import com.miledock.framework.common.result.CommonResult;
import com.miledock.module.app.controller.client.workspace.vo.WorkspaceRespVO;
import com.miledock.module.app.controller.client.workspace.vo.WorkspaceSaveReqVO;
import com.miledock.module.app.service.workspace.WorkspaceService;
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

/** 当前平台用户的工作区快照：桌面布局、应用分组与书签等。 */
@RestController
@RequestMapping(value = "/clientApi/workspace", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "我的空间布局")
@SaCheckLogin
@RequiredArgsConstructor
public class WorkspaceController {
    private final WorkspaceService workspaces;

    /**
     * 查询当前账号的工作区快照，登录后用于恢复桌面布局。
     * 无查询参数和请求体。成功为 HTTP 200；未登录或平台账号无效时返回业务码 401 或 403。
     *
     * @return 禁止浏览器缓存的快照响应，从未保存时 payload 为空
     */
    @GetMapping("/get")
    @Operation(summary = "查询我的工作区快照")
    public ResponseEntity<CommonResult<WorkspaceRespVO>> get() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(success(workspaces.get()));
    }

    /**
     * 保存当前账号的工作区快照，整体替换已有内容。
     * 成功为 HTTP 200；请求体非法时返回 400，未登录或平台账号无效时返回业务码 401 或 403。
     *
     * @param request JSON 请求体，包含工作区快照内容
     * @return 禁止浏览器缓存的保存结果
     */
    @PostMapping("/save")
    @Operation(summary = "保存我的工作区快照")
    public ResponseEntity<CommonResult<Boolean>> save(@RequestBody @Valid WorkspaceSaveReqVO request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(success(workspaces.save(request.payload())));
    }
}
