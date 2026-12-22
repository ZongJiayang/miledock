package com.miledock.trigger.exception;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotRoleException;
import cn.dev33.satoken.exception.NotPermissionException;
import com.miledock.api.response.ErrorResponse;
import com.miledock.types.exception.BusinessException;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.http.converter.HttpMessageNotReadableException;

/** 将请求、认证和业务异常转换为带错误码的 HTTP 响应。 */
@RestControllerAdvice
public class GlobalExceptionHandler {
    /**
     * 要求调用方先取得有效令牌，无需读取请求体。
     * @return HTTP 401，错误码为 UNAUTHENTICATED
     */
    @ExceptionHandler(NotLoginException.class)
    public ResponseEntity<ErrorResponse> unauthenticated() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
            .body(new ErrorResponse("UNAUTHENTICATED", "请先登录"));
    }

    /**
     * 拒绝已登录但缺少所需角色或权限的请求，无需读取请求体。
     * @return HTTP 403，错误码为 FORBIDDEN
     */
    @ExceptionHandler({NotRoleException.class, NotPermissionException.class})
    public ResponseEntity<ErrorResponse> forbidden() {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
            .body(new ErrorResponse("FORBIDDEN", "无权执行此操作"));
    }

    /**
     * 保留业务错误码并映射成 HTTP 状态，供客户端选择提示或重试。
     * @param e 业务处理过程中抛出的异常
     * @return 携带业务码和消息的错误响应，状态由错误码决定
     */
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ErrorResponse> business(BusinessException e) {
        HttpStatus status = switch (e.code()) {
            case "INVALID_CREDENTIALS", "UNAUTHENTICATED" -> HttpStatus.UNAUTHORIZED;
            case "INVALID_CSRF", "INVALID_ORIGIN" -> HttpStatus.FORBIDDEN;
            case "SYSTEM_ROLE_PROTECTED" -> HttpStatus.FORBIDDEN;
            case "USER_NOT_FOUND", "ROLE_NOT_FOUND" -> HttpStatus.NOT_FOUND;
            case "ROLE_EXISTS", "USERNAME_EXISTS", "USER_CONFLICT" -> HttpStatus.CONFLICT;
            default -> HttpStatus.BAD_REQUEST;
        };
        return ResponseEntity.status(status).body(new ErrorResponse(e.code(), e.getMessage()));
    }
    /**
     * 统一处理无法解析或未通过校验的请求。
     * @param e 框架解析请求体、绑定参数或校验入参时捕获的异常
     * @return HTTP 400，错误码为 INVALID_REQUEST
     */
    @ExceptionHandler({MethodArgumentNotValidException.class, MethodArgumentTypeMismatchException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<ErrorResponse> invalid(Exception e) {
        return ResponseEntity.badRequest().body(new ErrorResponse("INVALID_REQUEST", "请求参数不合法"));
    }
}
