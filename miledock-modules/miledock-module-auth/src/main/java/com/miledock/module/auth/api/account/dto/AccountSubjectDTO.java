package com.miledock.module.auth.api.account.dto;

import com.miledock.module.auth.enums.SubjectStatus;

/** 业务身份关联及校验会话所需的账号、身份版本。 */
public record AccountSubjectDTO(
        long accountId, long accountSubjectId, SubjectStatus status,
        long accountSessionVersion, long subjectSessionVersion) {}
