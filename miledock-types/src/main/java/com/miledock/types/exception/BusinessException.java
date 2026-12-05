package com.miledock.types.exception;

/** 携带供调用方识别的业务错误码，由入口层决定对应的 HTTP 状态。 */
public class BusinessException extends RuntimeException {
    private final String code;
    public BusinessException(String code, String message) { super(message); this.code = code; }
    public String code() { return code; }
}
