package com.miledock.module.auth.dal.mapper;

import com.miledock.module.auth.dal.dataobject.AuthSessionDO;
import com.miledock.module.auth.dal.dataobject.LoginLogDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 登录会话与登录日志的数据访问。 */
@Mapper
public interface AuthSessionMapper {
    int insertSession(@Param("session") AuthSessionDO session);

    boolean isActive(@Param("sessionId") String sessionId);

    int revokeSession(@Param("sessionId") String sessionId, @Param("reason") String reason, @Param("actor") Long actor);

    int revokeAccountSessions(@Param("accountId") long accountId, @Param("reason") String reason,
                              @Param("actor") Long actor);

    int updateActiveTime(@Param("sessionId") String sessionId);

    int insertLoginLog(@Param("entry") LoginLogDO entry);
}
