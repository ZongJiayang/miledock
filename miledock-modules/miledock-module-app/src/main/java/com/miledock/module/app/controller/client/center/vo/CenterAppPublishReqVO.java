package com.miledock.module.app.controller.client.center.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** 发布或取消发布我的应用。 */
public record CenterAppPublishReqVO(
        @Schema(description = "应用中心编码，最多 64 个字符")
        @NotBlank @Size(max = 64) String appCode,
        @Schema(description = "true 发布，false 取消发布")
        @NotNull Boolean published) {}
