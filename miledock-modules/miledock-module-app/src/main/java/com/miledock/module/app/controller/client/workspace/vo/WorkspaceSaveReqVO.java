package com.miledock.module.app.controller.client.workspace.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 保存工作区快照的请求体。 */
public record WorkspaceSaveReqVO(
        @Schema(description = "工作区 JSON 快照，与前端备份格式一致，最多 400 万字符")
        @NotBlank @Size(max = 4000000) String payload) {}
