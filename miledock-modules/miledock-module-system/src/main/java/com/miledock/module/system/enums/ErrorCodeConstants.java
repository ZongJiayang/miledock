package com.miledock.module.system.enums;

import com.miledock.framework.common.exception.ErrorCode;

/** 模块错误码。 */
public interface ErrorCodeConstants {
    ErrorCode PROTECTED = new ErrorCode(20001, "受保护的内置角色或最后一名超级管理员");
    ErrorCode INVALID_TREE = new ErrorCode(20002, "菜单父子关系无效");
    ErrorCode INVALID_GRANT = new ErrorCode(20003, "授权对象不存在或不可修改");
}
