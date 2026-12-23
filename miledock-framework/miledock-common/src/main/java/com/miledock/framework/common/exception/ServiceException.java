package com.miledock.framework.common.exception;

/** 可安全返回的业务异常。 */
public class ServiceException extends RuntimeException {
    private final ErrorCode error;

    public ServiceException(ErrorCode error) {
        super(error.msg());
        this.error = error;
    }

    public ErrorCode error() {
        return error;
    }
}
