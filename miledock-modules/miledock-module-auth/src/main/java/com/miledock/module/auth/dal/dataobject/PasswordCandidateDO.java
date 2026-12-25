package com.miledock.module.auth.dal.dataobject;

/** 内部验密记录，凭据哈希仅在认证服务内使用。 */
public record PasswordCandidateDO(long accountId, long subjectId, long accountVersion,
                                  long subjectVersion, String passwordHash, String businessSubjectId) {
    @Override
    public String toString() {
        return "PasswordCandidateDO[accountId=" + accountId + ", subjectId=" + subjectId + "]";
    }
}
