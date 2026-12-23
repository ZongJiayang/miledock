package com.miledock.module.auth.enums;

import com.miledock.framework.common.exception.ErrorCode;

/** 模块错误码。 */
public interface ErrorCodeConstants {
    ErrorCode INVALID = new ErrorCode(30001, "账号或密码错误");
    ErrorCode LIMIT = new ErrorCode(30002, "尝试过于频繁，请稍后重试");
}
