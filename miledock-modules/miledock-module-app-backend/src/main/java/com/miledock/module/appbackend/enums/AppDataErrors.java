package com.miledock.module.appbackend.enums;

import com.miledock.framework.common.exception.ErrorCode;

/** 应用数据服务错误码，按方案第 12 章划分，对外只暴露安全提示。 */
public final class AppDataErrors {
    public static final ErrorCode APP_NOT_FOUND = new ErrorCode(404, "应用不存在或无权访问");
    public static final ErrorCode APP_DISABLED = new ErrorCode(403, "应用已停用");
    public static final ErrorCode ENDPOINT_NOT_FOUND = new ErrorCode(404, "接口不存在");
    public static final ErrorCode ENDPOINT_NOT_PUBLISHED = new ErrorCode(400, "接口未发布");
    public static final ErrorCode ENDPOINT_DISABLED = new ErrorCode(403, "接口已禁用");
    public static final ErrorCode ENDPOINTS_PAUSED = new ErrorCode(403, "接口调用已暂停");
    public static final ErrorCode TABLE_NOT_FOUND = new ErrorCode(404, "数据表不存在");
    public static final ErrorCode RECORD_NOT_FOUND = new ErrorCode(404, "记录不存在");
    public static final ErrorCode SCHEMA_VERSION_CONFLICT = new ErrorCode(400, "Schema 版本不兼容");
    public static final ErrorCode VALIDATION_ERROR = new ErrorCode(400, "数据校验失败");
    public static final ErrorCode LIMIT_EXCEEDED = new ErrorCode(413, "超出资源限制");
    public static final ErrorCode EXECUTION_ERROR = new ErrorCode(400, "数据执行失败");
    public static final ErrorCode RATE_LIMITED = new ErrorCode(429, "请求过于频繁");

    private AppDataErrors() {}

    /** 带字段定位的校验错误，定位符只包含受控的字段名与下标。 */
    public static ErrorCode fieldError(String field, String message) {
        return new ErrorCode(VALIDATION_ERROR.code(), "数据校验失败：" + field + " " + message);
    }
}
