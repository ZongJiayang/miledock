package com.miledock.module.auth.service.loginlog;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.miledock.framework.common.page.PageParam;
import com.miledock.framework.common.page.PageResult;
import com.miledock.module.auth.controller.admin.loginlog.vo.LoginLogRespVO;
import com.miledock.module.auth.convert.loginlog.LoginLogConvert;
import com.miledock.module.auth.dal.dataobject.LoginLogDO;
import com.miledock.module.auth.dal.mapper.LoginLogMapper;

import jakarta.servlet.http.HttpServletRequest;

import lombok.RequiredArgsConstructor;

import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;

/** 登录日志写入与分页。 */
@Service
@RequiredArgsConstructor
public class LoginLogService {
    private final LoginLogMapper mapper;
    private final LoginLogConvert convert;

    public PageResult<LoginLogRespVO> page(PageParam q) {
        var p =
                mapper.selectPage(
                        mapper.page(q),
                        Wrappers.<LoginLogDO>lambdaQuery().orderByDesc(LoginLogDO::getId));
        return new PageResult<>(p.getRecords().stream().map(convert::view).toList(), p.getTotal());
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(Long uid, String username, String reason, HttpServletRequest request) {
        var row = new LoginLogDO();
        row.setUserId(uid);
        row.setIdentifier(username.substring(0, 1) + "***");
        row.setLoginType("USERNAME");
        row.setIp(request.getRemoteAddr());
        String agent = request.getHeader("User-Agent");
        row.setUserAgent(agent == null ? null : agent.substring(0, Math.min(512, agent.length())));
        row.setSuccess(reason == null);
        row.setReason(reason);
        row.setTraceId(MDC.get("traceId"));
        row.setLoginTime(OffsetDateTime.now());
        mapper.insert(row);
    }
}
