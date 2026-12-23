package com.miledock.module.system.convert.operationlog;

import com.miledock.framework.log.model.OperationRecord;
import com.miledock.module.system.controller.admin.operationlog.vo.OperationLogRespVO;
import com.miledock.module.system.dal.dataobject.OperationLogDO;

import org.mapstruct.*;

/** 操作日志转换。 */
@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface OperationLogConvert {
    OperationLogRespVO view(OperationLogDO obj);

    OperationLogDO entity(OperationRecord record);
}
