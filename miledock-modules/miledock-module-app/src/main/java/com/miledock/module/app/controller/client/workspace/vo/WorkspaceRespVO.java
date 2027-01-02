package com.miledock.module.app.controller.client.workspace.vo;

import io.swagger.v3.oas.annotations.media.Schema;

/** 工作区快照响应。账号从未保存时 payload 为空。 */
public record WorkspaceRespVO(
        @Schema(description = "工作区 JSON 快照，未保存过时为空")
        String payload,
        @Schema(description = "快照版本，取自最后更新时间")
        String version) {

    /** 构造未保存过快照的空响应。 */
    public static WorkspaceRespVO empty() {
        return new WorkspaceRespVO(null, null);
    }
}
