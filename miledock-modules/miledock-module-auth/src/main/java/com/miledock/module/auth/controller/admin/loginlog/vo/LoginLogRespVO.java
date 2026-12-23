package com.miledock.module.auth.controller.admin.loginlog.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

/** 登录日志。 */
@Schema(description = "登录日志")
public record LoginLogRespVO(
        @Schema(description = "主键") Long id,
        @Schema(description = "用户") Long userId,
        @Schema(description = "脱敏账号") String identifier,
        @Schema(description = "登录方式") String loginType,
        @Schema(description = "来源地址") String ip,
        @Schema(description = "客户端") String userAgent,
        @Schema(description = "成功") Boolean success,
        @Schema(description = "失败原因") String reason,
        @Schema(description = "链路号") String traceId,
        @Schema(description = "登录时间") OffsetDateTime loginTime) {}
