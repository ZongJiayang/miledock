package com.miledock.module.auth.dal.mapper;

import com.miledock.module.auth.dal.dataobject.LoginPolicyDO;
import com.miledock.module.auth.dal.dataobject.SessionSubjectDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 查询应用允许执行的登录策略。 */
@Mapper
public interface LoginPolicyMapper {
    LoginPolicyDO findEnabled(@Param("appId") long appId, @Param("code") String code);

    boolean isEnabled(@Param("appId") long appId, @Param("id") long id, @Param("authType") String authType,
                      @Param("subject") SessionSubjectDO subject);
}
