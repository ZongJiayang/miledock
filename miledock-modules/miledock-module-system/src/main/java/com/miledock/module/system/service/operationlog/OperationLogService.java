package com.miledock.module.system.service.operationlog;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.miledock.framework.common.page.PageParam;
import com.miledock.framework.common.page.PageResult;
import com.miledock.framework.log.handler.OperationHandler;
import com.miledock.framework.log.model.OperationRecord;
import com.miledock.module.system.controller.admin.operationlog.vo.OperationLogRespVO;
import com.miledock.module.system.convert.operationlog.OperationLogConvert;
import com.miledock.module.system.dal.dataobject.OperationLogDO;
import com.miledock.module.system.dal.mapper.OperationLogMapper;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 操作日志写入与分页。 */
@Service
@RequiredArgsConstructor
public class OperationLogService implements OperationHandler {
    private final OperationLogMapper mapper;
    private final OperationLogConvert convert;

    public PageResult<OperationLogRespVO> page(PageParam q) {
        var p =
                mapper.selectPage(
                        mapper.page(q),
                        Wrappers.<OperationLogDO>lambdaQuery().orderByDesc(OperationLogDO::getId));
        return new PageResult<>(p.getRecords().stream().map(convert::view).toList(), p.getTotal());
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void save(OperationRecord record) {
        var row = convert.entity(record);
        String content = record.module() + record.action();
        if (record.responseCode() != null) {
            String suffix = " [" + record.responseCode() + "]";
            int limit = 128 - suffix.length();
            if (content.codePointCount(0, content.length()) > limit)
                content = content.substring(0, content.offsetByCodePoints(0, limit));
            content += suffix;
        }
        row.setContent(content);
        mapper.insert(row);
    }
}
