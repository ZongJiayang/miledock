package com.miledock.common.pojo;

public record CommonResult<T>(int code, String message, T data) {
    public static <T> CommonResult<T> success(T data) {
        return new CommonResult<>(0, "成功", data);
    }

    public static CommonResult<Void> error(int code, String message) {
        return new CommonResult<>(code, message, null);
    }
}
