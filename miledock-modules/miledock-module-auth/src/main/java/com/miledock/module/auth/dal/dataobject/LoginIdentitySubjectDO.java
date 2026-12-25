package com.miledock.module.auth.dal.dataobject;

/**
 * 登录标识定位出的业务身份和会话版本。
 *
 * @param accountId 账号主键
 * @param accountSubjectId 身份关联主键
 * @param accountVersion 账号会话版本
 * @param subjectVersion 业务身份会话版本
 * @param businessSubjectId 来源系统的稳定主键
 */
public record LoginIdentitySubjectDO(long accountId, long accountSubjectId, long accountVersion,
                                     long subjectVersion, String businessSubjectId) {}
