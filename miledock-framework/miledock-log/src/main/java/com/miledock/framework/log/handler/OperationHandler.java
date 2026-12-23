package com.miledock.framework.log.handler;

import com.miledock.framework.log.model.OperationRecord;

/** 业务操作日志存储接口。 */
public interface OperationHandler {
    void save(OperationRecord record);
}
