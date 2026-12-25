package com.miledock.module.auth.service.account;

import com.miledock.module.auth.api.account.dto.AccountSubjectDTO;

/**
 * 通过凭据验证的业务身份。
 *
 * @param association 账号身份关联及会话版本
 * @param businessSubjectId 来源系统的稳定业务主键
 */
public record AuthenticatedSubject(AccountSubjectDTO association, String businessSubjectId) {}
