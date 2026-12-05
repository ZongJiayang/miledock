package com.miledock.api.response;

/** 接口错误体。客户端可按 code 处理分支，向用户展示 message。 */
public record ErrorResponse(String code, String message) {}
