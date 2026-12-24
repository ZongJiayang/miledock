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

}
