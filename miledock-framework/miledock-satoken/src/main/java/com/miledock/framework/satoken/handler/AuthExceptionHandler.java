package com.miledock.framework.satoken.handler;

import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.*;

import cn.dev33.satoken.exception.*;

import com.miledock.framework.web.exception.GlobalExceptionHandler;

import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** 统一登录与权限失败响应。 */
@RestControllerAdvice
@Order(0)
public class AuthExceptionHandler {
    @ExceptionHandler(NotLoginException.class)
    ResponseEntity<?> login() {
        return GlobalExceptionHandler.fail(HTTP_401);
    }

    @ExceptionHandler({NotPermissionException.class, NotRoleException.class})
    ResponseEntity<?> forbidden() {
        return GlobalExceptionHandler.fail(HTTP_403);
    }
}
