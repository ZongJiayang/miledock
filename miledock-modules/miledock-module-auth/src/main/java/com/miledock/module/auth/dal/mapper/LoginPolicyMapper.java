package com.miledock.module.auth.dal.mapper;

import com.miledock.module.auth.dal.dataobject.AppLoginPolicyDO;
import com.miledock.module.auth.dal.dataobject.LoginPolicyDO;
import com.miledock.module.auth.dal.dataobject.SessionSubjectDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** 查询应用允许执行的登录策略。 */
@Mapper
public interface LoginPolicyMapper {
    LoginPolicyDO findEnabled(@Param("appId") long appId, @Param("code") String code);

    LoginPolicyDO findEnabledById(@Param("appId") long appId, @Param("id") long id);

    List<AppLoginPolicyDO> listConfigurable(@Param("appId") long appId);

    AppLoginPolicyDO findByCode(@Param("appId") long appId, @Param("code") String code);

    int saveConfig(@Param("appId") long appId, @Param("policy") AppLoginPolicyDO policy, @Param("actor") Long actor);

    void retireChangedConfig(@Param("appId") long appId, @Param("policy") AppLoginPolicyDO policy,
                             @Param("actor") Long actor);

    boolean isEnabled(@Param("appId") long appId, @Param("id") long id, @Param("policyVersion") long policyVersion,
                      @Param("authType") String authType, @Param("subject") SessionSubjectDO subject);
}
