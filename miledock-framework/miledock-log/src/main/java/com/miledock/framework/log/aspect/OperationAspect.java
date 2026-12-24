package com.miledock.framework.log.aspect;

import com.miledock.framework.common.model.CurrentUser;
import com.miledock.framework.common.result.CommonResult;
import com.miledock.framework.log.annotation.OperationLog;
import com.miledock.framework.log.handler.OperationHandler;
import com.miledock.framework.log.model.OperationRecord;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.servlet.http.HttpServletRequest;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.slf4j.MDC;
import org.springframework.aop.support.AopUtils;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerMapping;

import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.time.OffsetDateTime;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/** 记录 MVC 方法的执行结果，日志持久化在业务事务之外。 */
@Aspect
@Component
@RequiredArgsConstructor
@Slf4j
public class OperationAspect {
    private static final Set<String> WRITE_METHODS = Set.of("POST", "PUT", "DELETE", "PATCH");
    private static final Set<String> AUDITED_IDS = Set.of("id", "userId", "roleId", "menuId");

    private final CurrentUser user;
    private final OperationHandler handler;

    @Around(
            "@within(org.springframework.web.bind.annotation.RestController)"
                    + " || @within(org.springframework.stereotype.Controller)"
                    + " || @annotation(com.miledock.framework.log.annotation.OperationLog)")
    public Object around(ProceedingJoinPoint point) throws Throwable {
        if (!(RequestContextHolder.getRequestAttributes()
                        instanceof ServletRequestAttributes attributes)
                || !(attributes
                                .getRequest()
                                .getAttribute(HandlerMapping.BEST_MATCHING_HANDLER_ATTRIBUTE)
                        instanceof HandlerMethod mapped)) return point.proceed();

        HttpServletRequest request = attributes.getRequest();
        Method method = mapped.getMethod();
        if (!method.equals(
                AopUtils.getMostSpecificMethod(
                        ((MethodSignature) point.getSignature()).getMethod(),
                        point.getTarget().getClass()))) return point.proceed();
        OperationLog operation = mapped.getMethodAnnotation(OperationLog.class);
        String verb = request.getMethod();
        String path =
                String.valueOf(
                        request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE));
        boolean enabled =
                operation != null
                        ? operation.enabled()
                        : path.startsWith("/admin-api/") && WRITE_METHODS.contains(verb);
        if (!enabled) return point.proceed();

        Long uid = currentUser();
        long start = System.nanoTime();
        OffsetDateTime now = OffsetDateTime.now();
        Object result = null;
        boolean completed = false;
        try {
            result = point.proceed();
            completed = true;
            return result;
        } finally {
            try {
                Tag tag =
                        AnnotatedElementUtils.findMergedAnnotation(mapped.getBeanType(), Tag.class);
                Operation doc = mapped.getMethodAnnotation(Operation.class);
                String module =
                        tag == null || tag.name().isBlank()
                                ? mapped.getBeanType().getSimpleName()
                                : tag.name();
                String action =
                        doc == null || doc.summary().isBlank() ? method.getName() : doc.summary();
                if (operation != null && StringUtils.hasText(operation.module()))
                    module = operation.module();
                if (operation != null && StringUtils.hasText(operation.action()))
                    action = operation.action();
                Object body =
                        result instanceof ResponseEntity<?> response ? response.getBody() : result;
                boolean success =
                        completed
                                && (!(result instanceof ResponseEntity<?> response)
                                        || response.getStatusCode().is2xxSuccessful())
                                && (!(body instanceof CommonResult<?> response)
                                        || response.code() == 0);
                Integer code =
                        operation != null && operation.recordResponse()
                                ? responseCode(result, body)
                                : null;
                handler.save(
                        new OperationRecord(
                                uid,
                                bounded(module, 64),
                                bounded(action, 64),
                                bounded(verb, 16),
                                bounded(path, 512),
                                operation == null || operation.recordRequest()
                                        ? bounded(
                                                requestSummary(method, point.getArgs(), verb, path),
                                                128)
                                        : null,
                                code,
                                bounded(request.getRemoteAddr(), 64),
                                success,
                                TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start),
                                MDC.get("traceId"),
                                now));
            } catch (Exception e) {
                log.error("操作日志入库失败 {}", e.getClass().getName());
            }
        }
    }

    private Long currentUser() {
        try {
            return user.id();
        } catch (RuntimeException e) {
            log.warn("无法读取操作日志用户 {}", e.getClass().getName());
            return null;
        }
    }

    private static Integer responseCode(Object result, Object body) {
        if (body instanceof CommonResult<?> response) return response.code();
        if (result instanceof ResponseEntity<?> response) return response.getStatusCode().value();
        return null;
    }

    /** 仅取白名单内已绑定的数字编号，始终跳过请求体、凭据和任意查询文本。 */
    private static String requestSummary(Method method, Object[] args, String verb, String path) {
        StringBuilder summary = new StringBuilder(verb).append(" ").append(path);
        Parameter[] parameters = method.getParameters();
        for (int i = 0; i < parameters.length; i++) {
            RequestParam binding = parameters[i].getAnnotation(RequestParam.class);
            if (binding == null || !(args[i] instanceof Long id) || id <= 0) continue;
            String name = binding.name();
            if (!StringUtils.hasText(name)) name = binding.value();
            if (!StringUtils.hasText(name)) name = parameters[i].getName();
            if (AUDITED_IDS.contains(name)) summary.append(" ").append(name).append("=").append(id);
        }
        return summary.toString();
    }

    private static String bounded(String value, int limit) {
        return value.length() <= limit || value.codePointCount(0, value.length()) <= limit
                ? value
                : value.substring(0, value.offsetByCodePoints(0, limit));
    }
}
