package com.miledock.module.auth.service.account;

import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.*;
import static com.miledock.framework.common.util.ServiceExceptionUtil.exception;

import com.miledock.framework.common.model.CurrentUser;
import com.miledock.framework.satoken.PasswordHasher;
import com.miledock.module.auth.api.account.dto.AccountSubjectDTO;
import com.miledock.module.auth.api.account.dto.SubjectKeyDTO;
import com.miledock.module.auth.dal.dataobject.AccountDO;
import com.miledock.module.auth.dal.dataobject.AccountSubjectDO;
import com.miledock.module.auth.dal.dataobject.PasswordCandidateDO;
import com.miledock.module.auth.dal.mapper.AccountMapper;
import com.miledock.module.auth.dal.mapper.PasswordAccountMapper;
import com.miledock.module.auth.enums.AccountStatus;
import com.miledock.module.auth.enums.SubjectStatus;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.regex.Pattern;

/** 维护账号级密码和业务身份对登录标识的显式授权。 */
@Service
@RequiredArgsConstructor
public class PasswordAccountServiceImpl implements PasswordAccountService {
    private static final Pattern USERNAME = Pattern.compile("[a-zA-Z0-9_.-]{3,64}");
    private final AccountMapper accounts;
    private final PasswordAccountMapper passwords;
    private final PasswordHasher hasher;
    private final CurrentUser currentUser;

    @Override
    @Transactional
    public void grantUsername(SubjectKeyDTO key, String username) {
        if (username == null || !USERNAME.matcher(username).matches()) {
            throw exception(HTTP_400);
        }
        accounts.lockSubjectKey(key);
        AccountSubjectDO subject = accounts.findCurrent(key);
        if (subject == null) {
            throw exception(HTTP_404);
        }
        requireActiveAccount(subject.accountId());
        Long actor = currentUser.id();
        passwords.insertUsername(subject.accountId(), username, actor);
        Long identityId = passwords.findUsername(subject.accountId(), username);
        if (identityId == null) {
            throw exception(HTTP_409);
        }
        passwords.grantUsername(identityId, subject.id(), actor);
    }

    @Override
    @Transactional
    public void replacePassword(long accountId, String password) {
        if (password == null || password.isBlank() || password.length() < 12 || password.length() > 128) {
            throw exception(HTTP_400);
        }
        String hash = hasher.hash(password);
        requireActiveAccount(accountId);
        Long actor = currentUser.id();
        passwords.replacePassword(accountId, hash, actor);
        passwords.revokeAccountSessions(accountId, actor);
    }

    @Override
    public AccountSubjectDTO authenticate(SubjectKeyDTO key, String username, String password) {
        if (username == null || !USERNAME.matcher(username).matches()
                || password == null || password.length() > 128) {
            return null;
        }
        PasswordCandidateDO candidate = passwords.findPassword(key, username);
        String hash = candidate == null ? null : candidate.passwordHash();
        if (!hasher.matches(password, hash) || candidate == null
                || !accounts.allowsSession(candidate.subjectId(), candidate.accountVersion(), candidate.subjectVersion())) {
            return null;
        }
        return new AccountSubjectDTO(candidate.accountId(), candidate.subjectId(), SubjectStatus.ACTIVE,
                candidate.accountVersion(), candidate.subjectVersion());
    }

    private void requireActiveAccount(long accountId) {
        AccountDO account = accounts.lockAccount(accountId);
        if (account == null || account.status() != AccountStatus.ACTIVE) {
            throw exception(HTTP_404);
        }
    }
}
