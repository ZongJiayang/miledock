package com.miledock.module.auth.dal.mapper;

import com.miledock.module.auth.api.account.dto.SubjectKeyDTO;
import com.miledock.module.auth.dal.dataobject.PasswordCandidateDO;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/** 账号自有密码和标识授权的数据访问。 */
@Mapper
public interface PasswordAccountMapper {
    @Insert("""
            INSERT INTO auth_account_identity
                (account_id, identity_type, identity_scope, identifier, verified, verified_time, creator, updater)
            VALUES (#{accountId}, 'USERNAME', 'GLOBAL', #{username}, true, now(), #{actor}, #{actor})
            ON CONFLICT (identity_type, identity_scope, identifier) WHERE NOT deleted DO NOTHING
            """)
    void insertUsername(@Param("accountId") long accountId, @Param("username") String username,
                        @Param("actor") Long actor);

    @Select("""
            SELECT id FROM auth_account_identity
            WHERE account_id = #{accountId} AND identity_type = 'USERNAME' AND identity_scope = 'GLOBAL'
              AND identifier = #{username} AND verified AND NOT deleted
            """)
    Long findUsername(@Param("accountId") long accountId, @Param("username") String username);

    @Insert("""
            INSERT INTO auth_account_identity_subject (identity_id, account_subject_id, creator, updater)
            VALUES (#{identityId}, #{subjectId}, #{actor}, #{actor})
            ON CONFLICT (identity_id, account_subject_id) WHERE NOT deleted DO NOTHING
            """)
    void grantUsername(@Param("identityId") long identityId, @Param("subjectId") long subjectId,
                       @Param("actor") Long actor);

    @Insert("""
            INSERT INTO auth_account_credential (account_id, credential_type, credential_hash, creator, updater)
            VALUES (#{accountId}, 'PASSWORD', #{hash}, #{actor}, #{actor})
            ON CONFLICT (account_id, credential_type) DO UPDATE SET credential_hash = excluded.credential_hash,
                status = 'ENABLED', version = auth_account_credential.version + 1, changed_time = now(),
                updater = excluded.updater, update_time = now()
            """)
    void replacePassword(@Param("accountId") long accountId, @Param("hash") String hash,
                         @Param("actor") Long actor);

    @Update("""
            UPDATE auth_account SET session_version = session_version + 1, updater = #{actor}, update_time = now()
            WHERE id = #{accountId}
            """)
    void revokeAccountSessions(@Param("accountId") long accountId, @Param("actor") Long actor);

    @Select("""
            SELECT a.id AS account_id, s.id AS subject_id, a.session_version AS account_version,
                   s.session_version AS subject_version, c.credential_hash AS password_hash
            FROM auth_account_identity i
            JOIN auth_account a ON a.id = i.account_id
            JOIN auth_account_identity_subject link ON link.identity_id = i.id AND NOT link.deleted
            JOIN auth_account_subject s ON s.id = link.account_subject_id AND s.account_id = i.account_id
            JOIN auth_account_credential c ON c.account_id = a.id
            WHERE i.identifier = #{username} AND i.identity_type = 'USERNAME' AND i.identity_scope = 'GLOBAL'
              AND i.verified AND NOT i.deleted AND NOT a.deleted AND NOT s.deleted AND NOT c.deleted
              AND s.subject_source = #{key.source} AND s.subject_scope = #{key.scope}
              AND s.subject_type = #{key.type} AND s.subject_id = #{key.subjectId}
              AND a.status = 'ACTIVE' AND a.security_status = 'NORMAL'
              AND (a.locked_until IS NULL OR a.locked_until <= now())
              AND s.status = 'ACTIVE' AND c.credential_type = 'PASSWORD' AND c.status = 'ENABLED'
            """)
    PasswordCandidateDO findPassword(@Param("key") SubjectKeyDTO key, @Param("username") String username);
}
