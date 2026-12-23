package com.miledock.common.exception;

import com.miledock.common.pojo.CommonResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<CommonResult<Void>> business(BusinessException ex) {
        return error(ex.error().code(), ex.getMessage());
    }

    @ExceptionHandler({org.springframework.validation.BindException.class,
            org.springframework.http.converter.HttpMessageNotReadableException.class,
            MethodArgumentTypeMismatchException.class})
    public ResponseEntity<CommonResult<Void>> invalidRequest() {
        return error(400, ErrorCode.INVALID_REQUEST.message());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<CommonResult<Void>> unexpected(Exception ex) {
        if (ex instanceof ErrorResponse response && response.getStatusCode().is4xxClientError()) {
            return ResponseEntity.status(response.getStatusCode()).headers(response.getHeaders())
                    .body(CommonResult.error(response.getStatusCode().value(), response.getBody().getTitle()));
        }
        log.error("请求处理失败", ex);
        return error(500, ErrorCode.INTERNAL_ERROR.message());
    }

    private ResponseEntity<CommonResult<Void>> error(int code, String message) {
        return ResponseEntity.status(code).body(CommonResult.error(code, message));
    }
}
