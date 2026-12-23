package com.miledock.framework.log.aspect;

import com.miledock.framework.common.model.CurrentUser;
import com.miledock.framework.log.annotation.OperationLog;
import com.miledock.framework.log.handler.OperationHandler;
import com.miledock.framework.log.model.OperationRecord;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.*;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.*;
import org.springframework.web.servlet.HandlerMapping;

import java.time.OffsetDateTime;

/** 在业务事务结束后写入操作结果。 */
@Aspect
@Component
@RequiredArgsConstructor
@Slf4j
public class OperationAspect {
    private final CurrentUser user;
    private final OperationHandler handler;

    @Around("@annotation(operation)")
    public Object around(ProceedingJoinPoint point, OperationLog operation) throws Throwable {
        var request =
                ((ServletRequestAttributes) RequestContextHolder.currentRequestAttributes())
                        .getRequest();
        Long uid = user.id();
        long start = System.nanoTime();
        boolean success = false;
        try {
            Object value = point.proceed();
            success = true;
            return value;
        } finally {
            try {
                handler.save(
                        new OperationRecord(
                                uid,
                                operation.module(),
                                operation.action(),
                                request.getMethod(),
                                String.valueOf(
                                        request.getAttribute(
                                                HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE)),
                                request.getRemoteAddr(),
                                success,
                                (System.nanoTime() - start) / 1000000,
                                MDC.get("traceId"),
                                OffsetDateTime.now()));
            } catch (Exception e) {
                log.error("操作日志入库失败 {}", e.getClass().getName());
            }
        }
    }
}
