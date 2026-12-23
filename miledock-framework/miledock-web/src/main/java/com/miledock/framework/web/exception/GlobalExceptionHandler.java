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

import java.util.Arrays;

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
                case 415 -> fail(HTTP_415);
                default -> fail(HTTP_400);
            };
        }
        if (ex instanceof DuplicateKeyException) return fail(HTTP_409);
        log.error(
                "请求异常 {} {}",
                ex.getClass().getName(),
                Arrays.toString(Arrays.stream(ex.getStackTrace()).limit(20).toArray()));
        return fail(HTTP_500);
    }
}
