package com.miledock.module.auth.dal.mapper;

import com.miledock.module.auth.api.account.dto.AccountSubjectDTO;
import com.miledock.module.auth.api.account.dto.SubjectKeyDTO;
import com.miledock.module.auth.dal.dataobject.AccountDO;
import com.miledock.module.auth.dal.dataobject.AccountSubjectDO;
import com.miledock.module.auth.dal.dataobject.SessionSubjectDO;
import com.miledock.module.auth.enums.AccountSecurityStatus;
import com.miledock.module.auth.enums.SubjectStatus;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.OffsetDateTime;

/** 统一账号生命周期及关联数据访问。 */
@Mapper
public interface AccountMapper {
    int lockSubjectKey(SubjectKeyDTO key);

    AccountDO lockAccount(long id);

    long insertAccount(@Param("actor") Long actor);

    AccountSubjectDO findCurrent(SubjectKeyDTO key);

    long insertSubject(@Param("accountId") long accountId, @Param("key") SubjectKeyDTO key,
                       @Param("actor") Long actor);

    void updateSubjectStatus(@Param("id") long id, @Param("status") SubjectStatus status,
                             @Param("actor") Long actor);

    boolean hasCurrentSubjects(long id);

    AccountSubjectDTO findSubject(SubjectKeyDTO key);

    boolean allowsSession(@Param("subjectId") long subjectId, @Param("accountVersion") long accountVersion,
                          @Param("subjectVersion") long subjectVersion);

    void cancelAccount(@Param("id") long id, @Param("actor") Long actor);

    void updateSecurity(@Param("id") long id, @Param("status") AccountSecurityStatus status,
                        @Param("lockedUntil") OffsetDateTime lockedUntil, @Param("actor") Long actor);
    void releaseSubjectIdentityLinks(@Param("subjectId") long subjectId, @Param("actor") Long actor);

    void releaseUnusedIdentities(@Param("accountId") long accountId, @Param("actor") Long actor);

    void releaseAccountIdentityLinks(@Param("accountId") long accountId, @Param("actor") Long actor);

    void releaseAccountIdentities(@Param("accountId") long accountId, @Param("actor") Long actor);

    void eraseCredentials(@Param("accountId") long accountId, @Param("actor") Long actor);

    void eraseUnusedPassword(@Param("accountId") long accountId, @Param("actor") Long actor);

    SessionSubjectDO findSessionSubject(@Param("subjectId") long subjectId,
                                        @Param("accountVersion") long accountVersion,
                                        @Param("subjectVersion") long subjectVersion);
}
