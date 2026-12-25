package com.miledock.module.auth.service.account;

import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_404;
import static com.miledock.framework.common.util.ServiceExceptionUtil.exception;

import com.miledock.framework.common.model.CurrentUser;
import com.miledock.module.auth.api.account.dto.AccountSubjectDTO;
import com.miledock.module.auth.api.account.dto.SubjectKeyDTO;
import com.miledock.module.auth.dal.dataobject.AccountDO;
import com.miledock.module.auth.dal.dataobject.AccountSubjectDO;
import com.miledock.module.auth.dal.mapper.AccountMapper;
import com.miledock.module.auth.enums.AccountSecurityStatus;
import com.miledock.module.auth.enums.AccountStatus;
import com.miledock.module.auth.enums.SubjectStatus;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Objects;

/** 在同一数据库事务内维护业务身份与统一账号。 */
@Service
@RequiredArgsConstructor
public class AccountServiceImpl implements AccountService {
    private final AccountMapper accounts;
    private final CurrentUser currentUser;

    @Override
    @Transactional
    public AccountSubjectDTO openSubject(SubjectKeyDTO key, Long trustedAccountId) {
        // 先锁业务键再锁账号。业务键锁覆盖尚无关联行的并发开户。
        accounts.lockSubjectKey(key);
        AccountSubjectDO subject = accounts.findCurrent(key);
        if (subject != null) {
            accounts.lockAccount(subject.accountId());
            if (subject.status() == SubjectStatus.DISABLED) {
                accounts.updateSubjectStatus(subject.id(), SubjectStatus.ACTIVE, currentUser.id());
            }
            return accounts.findSubject(key);
        }
        AccountDO candidate = trustedAccountId == null ? null : accounts.lockAccount(trustedAccountId);
        Long actor = currentUser.id();
        long accountId = candidate != null && candidate.status() == AccountStatus.ACTIVE
                ? candidate.id() : accounts.insertAccount(actor);
        accounts.insertSubject(accountId, key, actor);
        return accounts.findSubject(key);
    }

    @Override
    @Transactional
    public void closeSubject(SubjectKeyDTO key) {
        accounts.lockSubjectKey(key);
        AccountSubjectDO subject = accounts.findCurrent(key);
        if (subject != null && subject.status() == SubjectStatus.ACTIVE) {
            accounts.lockAccount(subject.accountId());
            accounts.updateSubjectStatus(subject.id(), SubjectStatus.DISABLED, currentUser.id());
        }
    }

    @Override
    @Transactional
    public void unbindSubject(SubjectKeyDTO key) {
        accounts.lockSubjectKey(key);
        AccountSubjectDO subject = accounts.findCurrent(key);
        if (subject == null) {
            return;
        }
        long accountId = subject.accountId();
        accounts.lockAccount(accountId);
        Long actor = currentUser.id();
        accounts.updateSubjectStatus(subject.id(), SubjectStatus.UNBOUND, actor);
        accounts.releaseSubjectIdentityLinks(subject.id(), actor);
        if (accounts.hasCurrentSubjects(accountId)) {
            accounts.releaseUnusedIdentities(accountId, actor);
            accounts.eraseUnusedPassword(accountId, actor);
            return;
        }
        accounts.cancelAccount(accountId, actor);
        accounts.releaseAccountIdentityLinks(accountId, actor);
        accounts.releaseAccountIdentities(accountId, actor);
        accounts.eraseCredentials(accountId, actor);
    }

    @Override
    public AccountSubjectDTO findSubject(SubjectKeyDTO key) {
        return accounts.findSubject(key);
    }

    @Override
    public boolean allowsSession(long subjectId, long accountVersion, long subjectVersion) {
        return accounts.allowsSession(subjectId, accountVersion, subjectVersion);
    }

    @Override
    @Transactional
    public void updateSecurity(long accountId, AccountSecurityStatus status, OffsetDateTime lockedUntil) {
        AccountDO account = accounts.lockAccount(accountId);
        if (account == null || account.status() != AccountStatus.ACTIVE) {
            throw exception(HTTP_404);
        }
        accounts.updateSecurity(accountId, Objects.requireNonNull(status), lockedUntil, currentUser.id());
    }
}
