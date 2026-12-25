package com.miledock.module.auth.dal.dataobject;

import com.miledock.module.auth.enums.AccountStatus;

/**
 * 生命周期操作锁定后读取的统一账号记录。
 */
public record AccountDO(long id, AccountStatus status, long sessionVersion) {
}
