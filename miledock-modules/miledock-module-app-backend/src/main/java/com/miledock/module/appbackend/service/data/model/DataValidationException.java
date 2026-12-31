package com.miledock.module.appbackend.service.data.model;

import com.miledock.module.appbackend.enums.AppDataErrors;
import com.miledock.framework.common.exception.ServiceException;

/** 业务数据与配置校验失败，携带受控字段定位。 */
public class DataValidationException extends ServiceException {
    private final String field;
    private final String detail;

    public DataValidationException(String field, String detail) {
        super(AppDataErrors.fieldError(field, detail));
        this.field = field;
        this.detail = detail;
    }

    /** 构造字段级校验异常，路径只应包含受控字段名与下标。 */
    public static DataValidationException field(String path, String detail) {
        return new DataValidationException(path, detail);
    }

    public String field() {
        return field;
    }

    public String detail() {
        return detail;
    }
}
