package com.miledock.module.system.controller.admin.operationlog.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

/** 操作日志。 */
@Schema(description = "操作日志")
public record OperationLogRespVO(
        @Schema(description = "主键") Long id,
        @Schema(description = "操作人") Long userId,
        @Schema(description = "模块") String module,
        @Schema(description = "操作类型") String action,
        @Schema(description = "操作内容") String content,
        @Schema(description = "请求方法") String method,
        @Schema(description = "请求路径") String path,
        @Schema(description = "脱敏请求摘要") String requestInfo,
        @Schema(description = "来源地址") String ip,
        @Schema(description = "成功") Boolean success,
        @Schema(description = "耗时毫秒") Long duration,
        @Schema(description = "链路号") String traceId,
        @Schema(description = "操作时间") OffsetDateTime operateTime) {}
