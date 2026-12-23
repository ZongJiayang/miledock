package com.miledock.framework.log.model;

import java.time.OffsetDateTime;

/** 操作快照，不采集请求体和查询参数。 */
public record OperationRecord(
        Long userId,
        String module,
        String action,
        String method,
        String path,
        String ip,
        boolean success,
        long duration,
        String traceId,
        OffsetDateTime operateTime) {}
