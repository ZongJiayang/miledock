package com.miledock.module.auth.dal.mapper;

import com.miledock.module.auth.dal.dataobject.LoginIdentitySubjectDO;
import com.miledock.module.auth.dal.dataobject.LoginPolicyDO;
import com.miledock.module.auth.enums.LoginIdentityType;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** 联系方式及第三方标识的绑定和身份查询。 */
@Mapper
public interface LoginIdentityMapper {
    void insert(@Param("accountId") long accountId, @Param("type") LoginIdentityType type,
                @Param("scope") String scope, @Param("identifier") String identifier, @Param("actor") Long actor);

    Long findOwned(@Param("accountId") long accountId, @Param("type") LoginIdentityType type,
                   @Param("scope") String scope, @Param("identifier") String identifier);

    void grant(@Param("identityId") long identityId, @Param("subjectId") long subjectId, @Param("actor") Long actor);

    boolean policyAllows(@Param("id") long id, @Param("type") LoginIdentityType type);

    List<LoginIdentitySubjectDO> findSubjects(@Param("policy") LoginPolicyDO policy, @Param("type") LoginIdentityType type,
                                              @Param("scope") String scope, @Param("identifier") String identifier);
}
