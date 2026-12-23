package com.miledock.framework.log.model;

import java.time.OffsetDateTime;

/** 操作快照，仅包含允许写入审计表的摘要。 */
public record OperationRecord(
        Long userId,
        String module,
        String action,
        String method,
        String path,
        String requestInfo,
        Integer responseCode,
        String ip,
        boolean success,
        long duration,
        String traceId,
        OffsetDateTime operateTime) {}
