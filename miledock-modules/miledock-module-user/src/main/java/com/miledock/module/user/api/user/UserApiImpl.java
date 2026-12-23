package com.miledock.module.user.api.user;

import com.miledock.module.user.api.user.dto.UserCreateReqDTO;
import com.miledock.module.user.api.user.dto.UserRespDTO;
import com.miledock.module.user.service.user.UserService;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

import java.util.Collection;

/** 用户中心调用入口。 */
@Service
@RequiredArgsConstructor
public class UserApiImpl implements UserApi {
    private final UserService service;

    @Override
    public Long register(UserCreateReqDTO req) {
        return service.register(req);
    }

    @Override
    public UserRespDTO getUser(long id) {
        return service.getUser(id);
    }

    @Override
    public Long authenticate(String username, String password, String ip) {
        return service.authenticate(username, password, ip);
    }

    @Override
    public long countEnabled(Collection<Long> ids) {
        return service.countEnabled(ids);
    }
}
