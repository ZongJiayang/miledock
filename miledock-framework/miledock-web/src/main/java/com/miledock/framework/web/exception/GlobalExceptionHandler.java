package com.miledock.framework.web.exception;

import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.*;

import com.miledock.framework.common.exception.ErrorCode;
import com.miledock.framework.common.exception.ServiceException;
import com.miledock.framework.common.result.CommonResult;

import jakarta.validation.ConstraintViolationException;

import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.TypeMismatchException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.*;

import java.sql.SQLException;
import java.util.Arrays;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** 统一异常响应，堆栈不含原始参数。 */
@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {
    public static ResponseEntity<CommonResult<Void>> fail(ErrorCode e) {
        return ResponseEntity.status(e.code() < 600 ? e.code() : 400).body(CommonResult.error(e));
    }

    @ExceptionHandler(ServiceException.class)
    ResponseEntity<?> business(ServiceException ex) {
        return fail(ex.error());
    }

    @ExceptionHandler({
        HttpMessageNotReadableException.class,
        TypeMismatchException.class,
        BindException.class,
        ConstraintViolationException.class
    })
    ResponseEntity<?> invalid() {
        return fail(HTTP_400);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<?> other(Exception ex) {
        if (ex instanceof ErrorResponse response) {
            return switch (response.getStatusCode().value()) {
                case 404 -> fail(HTTP_404);
                case 405 -> fail(HTTP_405);
                case 413 -> fail(HTTP_413);
                case 415 -> fail(HTTP_415);
                default -> fail(HTTP_400);
            };
        }
        if (ex instanceof DuplicateKeyException) return fail(HTTP_409);
        String newline = System.lineSeparator();
        // 仅记录异常类型和标准 SQLState，避免异常消息泄露连接信息或请求参数。
        String causes = Stream.iterate(ex.getCause(), cause -> cause != null, Throwable::getCause)
                .limit(8)
                .map(GlobalExceptionHandler::describeCause)
                .collect(Collectors.joining(newline));
        String stackTrace = Arrays.stream(ex.getStackTrace())
                .limit(20)
                .map(frame -> "\tat " + frame)
                .collect(Collectors.joining(newline));
        log.error(
                "请求异常{}{}{}{}{}",
                newline,
                ex.getClass().getName(),
                newline,
                stackTrace,
                causes.isEmpty() ? "" : newline + causes);
        return fail(HTTP_500);
    }

    private static String describeCause(Throwable cause) {
        String type = "Caused by: " + cause.getClass().getName();
        if (cause instanceof SQLException sql) {
            String state = sql.getSQLState();
            if (state != null && state.matches("[A-Z0-9]{5}")) {
                return type + " (SQLState " + state + ")";
            }
        }
        return type;
    }
}
