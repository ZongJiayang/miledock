package com.miledock.module.user.api.user;

/** 事务内通知授权模块校验停用并清理删除关系。 */
public record UserChanging(long userId, boolean delete) {}
