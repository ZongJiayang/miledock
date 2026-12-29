package com.miledock.module.auth.dal.mapper;

import com.miledock.module.auth.dal.dataobject.AuthSessionDO;
import com.miledock.module.auth.dal.dataobject.LoginLogDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 登录会话与登录日志的数据访问。 */
@Mapper
public interface AuthSessionMapper {
    int insertSession(@Param("session") AuthSessionDO session);

    /** 会话仍有效且签发版本与应用当前会话版本一致时才视为活跃。 */
    boolean isActive(@Param("sessionId") String sessionId, @Param("appVersion") long appVersion);

    int revokeSession(@Param("sessionId") String sessionId, @Param("reason") String reason, @Param("actor") Long actor);

    int revokeAccountSessions(@Param("accountId") long accountId, @Param("reason") String reason,
                              @Param("actor") Long actor);

    int updateActiveTime(@Param("sessionId") String sessionId);

    int insertLoginLog(@Param("entry") LoginLogDO entry);
}
