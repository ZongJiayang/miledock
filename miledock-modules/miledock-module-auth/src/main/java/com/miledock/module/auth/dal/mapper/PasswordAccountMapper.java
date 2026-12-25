package com.miledock.module.auth.dal.mapper;

import com.miledock.module.auth.api.account.dto.SubjectKeyDTO;
import com.miledock.module.auth.dal.dataobject.PasswordCandidateDO;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** Auth 自有密码及会话撤销版本的数据访问。 */
@Mapper
public interface PasswordAccountMapper {
    void replacePassword(@Param("accountId") long accountId, @Param("hash") String hash,
                         @Param("actor") Long actor);

    void revokeAccountSessions(@Param("accountId") long accountId, @Param("actor") Long actor);

    PasswordCandidateDO findPassword(@Param("key") SubjectKeyDTO key, @Param("username") String username);

    List<PasswordCandidateDO> findLoginCandidates(@Param("source") String source, @Param("scope") String scope,
                                                @Param("type") String type, @Param("username") String username);
}
