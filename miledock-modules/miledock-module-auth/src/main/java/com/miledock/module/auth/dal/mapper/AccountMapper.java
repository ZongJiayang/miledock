package com.miledock.module.auth.dal.mapper;

import com.miledock.module.auth.api.account.dto.AccountSubjectDTO;
import com.miledock.module.auth.api.account.dto.SubjectKeyDTO;
import com.miledock.module.auth.dal.dataobject.AccountDO;
import com.miledock.module.auth.dal.dataobject.AccountSubjectDO;
import com.miledock.module.auth.enums.AccountSecurityStatus;
import com.miledock.module.auth.enums.SubjectStatus;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import org.apache.ibatis.annotations.Delete;

import java.time.OffsetDateTime;

/** 统一账号生命周期及关联数据访问。 */
@Mapper
public interface AccountMapper {
    @Select("""
            SELECT 1 FROM pg_advisory_xact_lock(
                hashtextextended(jsonb_build_array('miledock-auth-subject',
                    CAST(#{source} AS text), CAST(#{scope} AS text),
                    CAST(#{type} AS text), CAST(#{subjectId} AS text))::text, 0))
            """)
    int lockSubjectKey(SubjectKeyDTO key);

    @Select("SELECT id, status, session_version FROM auth_account WHERE id = #{id} AND NOT deleted FOR UPDATE")
    AccountDO lockAccount(long id);

    @Select(value = "INSERT INTO auth_account (creator, updater) VALUES (#{actor}, #{actor}) RETURNING id",
            affectData = true)
    long insertAccount(@Param("actor") Long actor);

    @Select("""
            SELECT s.id, s.account_id, s.status, s.session_version
            FROM auth_account_subject s
            WHERE s.subject_source = #{source} AND s.subject_scope = #{scope}
              AND s.subject_type = #{type} AND s.subject_id = #{subjectId}
              AND s.status IN ('ACTIVE', 'DISABLED') AND NOT s.deleted
            """)
    AccountSubjectDO findCurrent(SubjectKeyDTO key);

    @Select(value = """
            INSERT INTO auth_account_subject
                (account_id, subject_source, subject_scope, subject_type, subject_id, creator, updater)
            VALUES (#{accountId}, #{key.source}, #{key.scope}, #{key.type}, #{key.subjectId}, #{actor}, #{actor})
            RETURNING id
            """, affectData = true)
    long insertSubject(@Param("accountId") long accountId, @Param("key") SubjectKeyDTO key,
                       @Param("actor") Long actor);

    @Update("""
            UPDATE auth_account_subject
            SET status = #{status}, status_time = now(), session_version = session_version + 1,
                updater = #{actor}, update_time = now()
            WHERE id = #{id}
            """)
    void updateSubjectStatus(@Param("id") long id, @Param("status") SubjectStatus status,
                             @Param("actor") Long actor);

    @Select("""
            SELECT EXISTS (SELECT 1 FROM auth_account_subject
                WHERE account_id = #{id} AND status IN ('ACTIVE', 'DISABLED') AND NOT deleted)
            """)
    boolean hasCurrentSubjects(long id);

    @Select("""
            SELECT a.id AS account_id, s.id AS account_subject_id, s.status,
                   a.session_version AS account_session_version, s.session_version AS subject_session_version
            FROM auth_account_subject s JOIN auth_account a ON a.id = s.account_id
            WHERE s.subject_source = #{source} AND s.subject_scope = #{scope}
              AND s.subject_type = #{type} AND s.subject_id = #{subjectId}
              AND s.status IN ('ACTIVE', 'DISABLED') AND NOT s.deleted AND NOT a.deleted
            """)
    AccountSubjectDTO findSubject(SubjectKeyDTO key);

    @Select("""
            SELECT EXISTS (
                SELECT 1 FROM auth_account_subject s JOIN auth_account a ON a.id = s.account_id
                WHERE s.id = #{subjectId} AND s.status = 'ACTIVE'
                  AND a.status = 'ACTIVE' AND a.security_status = 'NORMAL'
                  AND (a.locked_until IS NULL OR a.locked_until <= now())
                  AND a.session_version = #{accountVersion} AND s.session_version = #{subjectVersion}
                  AND NOT s.deleted AND NOT a.deleted)
            """)
    boolean allowsSession(@Param("subjectId") long subjectId, @Param("accountVersion") long accountVersion,
                          @Param("subjectVersion") long subjectVersion);

    @Update("""
            UPDATE auth_account
            SET status = 'CANCELLED', cancelled_time = now(), session_version = session_version + 1,
                updater = #{actor}, update_time = now()
            WHERE id = #{id}
            """)
    void cancelAccount(@Param("id") long id, @Param("actor") Long actor);

    @Update("""
            UPDATE auth_account
            SET security_status = #{status}, locked_until = #{lockedUntil},
                session_version = session_version + 1, updater = #{actor}, update_time = now()
            WHERE id = #{id} AND status = 'ACTIVE' AND NOT deleted
              AND (security_status IS DISTINCT FROM #{status}
                   OR locked_until IS DISTINCT FROM CAST(#{lockedUntil} AS timestamptz))
            """)
    void updateSecurity(@Param("id") long id, @Param("status") AccountSecurityStatus status,
                        @Param("lockedUntil") OffsetDateTime lockedUntil, @Param("actor") Long actor);

    @Delete("DELETE FROM auth_account_identity_subject WHERE account_subject_id = #{subjectId}")
    void deleteSubjectIdentityLinks(long subjectId);

    @Delete("""
            DELETE FROM auth_account_identity i
            WHERE i.account_id = #{accountId} AND NOT EXISTS (
                SELECT 1 FROM auth_account_identity_subject link
                JOIN auth_account_subject s ON s.id = link.account_subject_id
                WHERE link.identity_id = i.id AND s.account_id = i.account_id
                  AND s.status IN ('ACTIVE', 'DISABLED') AND NOT s.deleted AND NOT link.deleted)
            """)
    void deleteUnusedIdentities(long accountId);

    @Delete("""
            DELETE FROM auth_account_identity_subject link USING auth_account_identity i
            WHERE link.identity_id = i.id AND i.account_id = #{accountId}
            """)
    void deleteAccountIdentityLinks(long accountId);

    @Delete("DELETE FROM auth_account_identity WHERE account_id = #{accountId}")
    void deleteAccountIdentities(long accountId);

    @Delete("DELETE FROM auth_account_credential WHERE account_id = #{accountId}")
    void deleteCredentials(long accountId);

    @Delete("""
            DELETE FROM auth_account_credential c
            WHERE c.account_id = #{accountId} AND c.credential_type = 'PASSWORD'
              AND NOT EXISTS (SELECT 1 FROM auth_account_identity i
                  WHERE i.account_id = c.account_id AND i.identity_type = 'USERNAME'
                    AND i.verified AND NOT i.deleted)
            """)
    void deleteUnusedPassword(long accountId);
}
