package com.miledock.module.auth.dal.dataobject;

/**
 * 有效会话关联的账号和业务身份。
 *
 * @param accountId 统一账号主键
 * @param accountSubjectId 账号身份关联主键
 * @param subjectSource 业务身份来源
 * @param subjectScope 业务命名空间
 * @param subjectType 业务身份类型
 * @param subjectId 来源系统的业务主键
 */
public record SessionSubjectDO(long accountId, long accountSubjectId, String subjectSource,
                               String subjectScope, String subjectType, String subjectId) {}
