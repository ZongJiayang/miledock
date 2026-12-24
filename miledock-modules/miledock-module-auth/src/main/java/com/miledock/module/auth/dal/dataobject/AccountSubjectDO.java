package com.miledock.module.auth.dal.dataobject;

import com.miledock.module.auth.enums.SubjectStatus;

/** 业务身份关联的当前状态及会话版本。 */
public record AccountSubjectDO(long id, long accountId, SubjectStatus status, long sessionVersion) {}
