package com.miledock.module.auth.controller.client.auth.vo;

import io.swagger.v3.oas.annotations.media.Schema;

/** 服务端会话。 */
@Schema(description = "服务端会话")
public record LoginRespVO(
        @Schema(description = "请求头令牌") String token,
        @Schema(description = "有效秒数") long expiresIn) {}
