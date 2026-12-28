package com.miledock.module.auth.service.account;

import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.*;
import static com.miledock.framework.common.util.ServiceExceptionUtil.exception;

import com.miledock.framework.common.model.CurrentUser;
import com.miledock.module.auth.api.account.dto.AccountSubjectDTO;
import com.miledock.module.auth.api.account.dto.SubjectKeyDTO;
import com.miledock.module.auth.dal.dataobject.*;
import com.miledock.module.auth.dal.mapper.AccountMapper;
import com.miledock.module.auth.dal.mapper.LoginIdentityMapper;
import com.miledock.module.auth.enums.AccountStatus;
import com.miledock.module.auth.enums.LoginIdentityType;
import com.miledock.module.auth.enums.SubjectStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** 在账号与身份生命周期锁下维护可信绑定，登录时只查询已有关系。 */
@Service
@RequiredArgsConstructor
public class LoginIdentityServiceImpl implements LoginIdentityService {
    private final AccountMapper accounts;
    private final LoginIdentityMapper identities;
    private final CurrentUser currentUser;

    @Override
    @Transactional
    public void grantVerified(SubjectKeyDTO key, LoginIdentityType type, String scope, String identifier) {
        String normalized = type == null ? null : type.normalize(identifier);
        if (normalized == null || scope == null || scope.isBlank() || scope.length() > 64
                || (type != LoginIdentityType.OPEN_ID && !DEFAULT_SCOPE.equals(scope))) {
            throw exception(HTTP_400);
        }
        accounts.lockSubjectKey(key);
        AccountSubjectDO subject = accounts.findCurrent(key);
        if (subject == null) {
            throw exception(HTTP_404);
        }
        AccountDO account = accounts.lockAccount(subject.accountId());
        if (account == null || account.status() != AccountStatus.ACTIVE) {
            throw exception(HTTP_404);
        }

        // 已被其他账号占用的标识保留原归属，禁止通过绑定隐式合并账号。
        Long actor = currentUser.id();
        identities.insert(account.id(), type, scope, normalized, actor);
        Long identityId = identities.findOwned(account.id(), type, scope, normalized);
        if (identityId == null) {
            throw exception(HTTP_409);
        }
        identities.grant(identityId, subject.id(), actor);
    }

    @Override
    public void requireAllowed(LoginPolicyDO policy, LoginIdentityType type) {
        if (!identities.policyAllows(policy.id(), type)) {
            throw exception(HTTP_403);
        }
    }

    @Override
    public AuthenticatedSubject resolve(LoginPolicyDO policy, LoginIdentityType type, String scope, String identifier) {
        String normalized = type.normalize(identifier);
        if (normalized == null || !policy.identityType().equals(type)) {
            return null;
        }
        List<LoginIdentitySubjectDO> candidates = identities.findSubjects(policy, type, scope, normalized);
        if (candidates.size() != 1) {
            return null;
        }
        LoginIdentitySubjectDO candidate = candidates.getFirst();
        AccountSubjectDTO subject = new AccountSubjectDTO(candidate.accountId(), candidate.accountSubjectId(),
                SubjectStatus.ACTIVE, candidate.accountVersion(), candidate.subjectVersion());
        return new AuthenticatedSubject(subject, candidate.businessSubjectId());
    }
}
