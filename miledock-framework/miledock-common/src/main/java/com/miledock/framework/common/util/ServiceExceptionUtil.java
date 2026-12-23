package com.miledock.framework.common.util;

import com.miledock.framework.common.exception.ErrorCode;
import com.miledock.framework.common.exception.ServiceException;

/** 业务断言与异常构造。 */
public final class ServiceExceptionUtil {
    private ServiceExceptionUtil() {}

    public static ServiceException exception(ErrorCode error) {
        return new ServiceException(error);
    }

    public static void require(boolean condition, ErrorCode error) {
        if (!condition) throw exception(error);
    }
}
