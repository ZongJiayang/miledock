package com.miledock.module.user.enums;

import com.miledock.framework.common.exception.ErrorCode;

/** 模块错误码。 */
public interface ErrorCodeConstants {
    ErrorCode DUPLICATE = new ErrorCode(10001, "账号已存在");
    ErrorCode BAD_PASSWORD = new ErrorCode(10002, "原密码错误");
}
