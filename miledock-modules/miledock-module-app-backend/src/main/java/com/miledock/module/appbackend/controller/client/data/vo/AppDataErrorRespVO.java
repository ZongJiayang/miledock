package com.miledock.module.appbackend.controller.client.data.vo;

import tools.jackson.databind.JsonNode;

/** 调用失败时的统一安全错误结构，包含可定位的字段错误但不泄露内部实现。 */
public record AppDataErrorRespVO(
        String code,
        String message,
        String traceId,
        java.util.List<FieldError> fieldErrors) {
    /** 字段级错误项。 */
    public record FieldError(String field, String code, String message) {}
}
