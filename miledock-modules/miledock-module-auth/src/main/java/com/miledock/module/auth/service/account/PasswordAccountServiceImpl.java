package com.miledock.module.auth.service.account;

import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.*;
import static com.miledock.framework.common.util.ServiceExceptionUtil.exception;

import com.miledock.framework.common.model.CurrentUser;
import com.miledock.framework.satoken.PasswordHasher;
import com.miledock.module.auth.api.account.dto.AccountSubjectDTO;
import com.miledock.module.auth.api.account.dto.SubjectKeyDTO;
import com.miledock.module.auth.dal.dataobject.AccountDO;
import com.miledock.module.auth.dal.dataobject.PasswordCandidateDO;
import com.miledock.module.auth.dal.mapper.AccountMapper;
import com.miledock.module.auth.dal.mapper.PasswordAccountMapper;
import com.miledock.module.auth.enums.AccountStatus;
import com.miledock.module.auth.enums.LoginIdentityType;
import com.miledock.module.auth.enums.SubjectStatus;
import static com.miledock.module.auth.service.account.LoginIdentityService.DEFAULT_SCOPE;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** 维护账号级密码和业务身份对登录标识的显式授权。 */
@Service
@RequiredArgsConstructor
public class PasswordAccountServiceImpl implements PasswordAccountService {
    private final AccountMapper accounts;
    private final PasswordAccountMapper passwords;
    private final LoginIdentityService identities;
    private final PasswordHasher hasher;
    private final CurrentUser currentUser;

    @Override
    public void grantUsername(SubjectKeyDTO key, String username) {
        identities.grantVerified(key, LoginIdentityType.USERNAME, DEFAULT_SCOPE, username);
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
    @Transactional
    public long registerPlatformUser(String username, String password, String displayName) {
        String normalized = LoginIdentityType.USERNAME.normalize(username);
        if (normalized == null || password == null || password.isBlank()
                || password.length() < 12 || password.length() > 128) {
            throw exception(HTTP_400);
        }
        // 明文仅在服务端内存中哈希，数据库函数只接收哈希，符合升级脚本“禁止传明文”约束。
        String hash = hasher.hash(password);
        String name = displayName == null ? null : displayName.strip();
        if (name != null && (name.isEmpty() || name.length() > 64)) {
            name = null;
        }
        return passwords.registerPlatformUser(normalized, hash, name);
    }

    @Override
    public AccountSubjectDTO authenticate(SubjectKeyDTO key, String username, String password) {
        if (!validInput(username, password)) {
            return null;
        }
        return verifyPassword(passwords.findPassword(key, username), password);
    }

    @Override
    public AuthenticatedSubject authenticateForLogin(String source, String scope, String type,
                                                     LoginIdentityType identityType, String username, String password) {
        if (identityType != LoginIdentityType.USERNAME || !validInput(username, password)) {
            return null;
        }
        List<PasswordCandidateDO> candidates = passwords.findLoginCandidates(source, scope, type, username);
        PasswordCandidateDO candidate = candidates.size() == 1 ? candidates.getFirst() : null;
        AccountSubjectDTO subject = verifyPassword(candidate, password);
        return subject == null ? null : new AuthenticatedSubject(subject, candidate.businessSubjectId());
    }

    private boolean validInput(String username, String password) {
        return LoginIdentityType.USERNAME.normalize(username) != null
                && password != null && password.length() <= 128;
    }

    private AccountSubjectDTO verifyPassword(PasswordCandidateDO candidate, String password) {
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
