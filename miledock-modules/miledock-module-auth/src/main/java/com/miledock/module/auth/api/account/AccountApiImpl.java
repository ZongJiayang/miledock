package com.miledock.module.auth.api.account;

import com.miledock.module.auth.api.account.dto.AccountSubjectDTO;
import com.miledock.module.auth.api.account.dto.SubjectKeyDTO;
import com.miledock.module.auth.service.account.AccountService;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

/** 统一账号的服务内入口。 */
@Component
@RequiredArgsConstructor
public class AccountApiImpl implements AccountApi {
    private final AccountService accounts;

    @Override
    public AccountSubjectDTO openSubject(SubjectKeyDTO key, Long trustedAccountId) {
        return accounts.openSubject(key, trustedAccountId);
    }

    @Override
    public void closeSubject(SubjectKeyDTO key) {
        accounts.closeSubject(key);
    }

    @Override
    public void unbindSubject(SubjectKeyDTO key) {
        accounts.unbindSubject(key);
    }

    @Override
    public AccountSubjectDTO findSubject(SubjectKeyDTO key) {
        return accounts.findSubject(key);
    }

    @Override
    public boolean allowsSession(long subjectId, long accountVersion, long subjectVersion) {
        return accounts.allowsSession(subjectId, accountVersion, subjectVersion);
    }
}
