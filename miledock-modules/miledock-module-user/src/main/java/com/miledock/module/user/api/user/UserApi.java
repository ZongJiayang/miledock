package com.miledock.module.user.api.user;

import com.miledock.module.user.api.user.dto.UserCreateReqDTO;
import com.miledock.module.user.api.user.dto.UserRespDTO;

import java.util.Collection;

/** 用户模块公开接口。 */
public interface UserApi {
    Long register(UserCreateReqDTO req);

    UserRespDTO getUser(long id);

    Long authenticate(String username, String password, String ip);

    long countEnabled(Collection<Long> ids);
}
