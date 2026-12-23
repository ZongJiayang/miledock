package com.miledock.framework.common.result;

import com.miledock.framework.common.exception.ErrorCode;

import io.swagger.v3.oas.annotations.media.Schema;

/** 统一接口响应。 */
public record CommonResult<T>(
        @Schema(description = "业务码，零表示成功") int code,
        @Schema(description = "响应提示") String msg,
        @Schema(description = "业务数据") T data) {
    public static <T> CommonResult<T> success(T data) {
        return new CommonResult<>(0, "成功", data);
    }

    public static CommonResult<Void> error(ErrorCode error) {
        return new CommonResult<>(error.code(), error.msg(), null);
    }
}
