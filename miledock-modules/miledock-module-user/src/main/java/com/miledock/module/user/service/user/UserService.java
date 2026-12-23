package com.miledock.module.user.service.user;

import com.miledock.framework.common.page.PageResult;
import com.miledock.module.user.api.user.dto.UserCreateReqDTO;
import com.miledock.module.user.api.user.dto.UserRespDTO;
import com.miledock.module.user.controller.admin.user.vo.UserCreateReqVO;
import com.miledock.module.user.controller.admin.user.vo.UserPageReqVO;
import com.miledock.module.user.controller.admin.user.vo.UserResetReqVO;
import com.miledock.module.user.controller.admin.user.vo.UserRespVO;
import com.miledock.module.user.controller.admin.user.vo.UserStatusReqVO;
import com.miledock.module.user.controller.admin.user.vo.UserUpdateReqVO;
import com.miledock.module.user.controller.client.profile.vo.PasswordUpdateReqVO;
import com.miledock.module.user.controller.client.profile.vo.ProfileRespVO;
import com.miledock.module.user.controller.client.profile.vo.ProfileUpdateReqVO;

import java.util.Collection;

/** 用户与账号管理。 */
public interface UserService {
    Long register(UserCreateReqDTO req);

    UserRespDTO getUser(long id);

    Long authenticate(String username, String password, String ip);

    long countEnabled(Collection<Long> ids);

    PageResult<UserRespVO> page(UserPageReqVO q);

    UserRespVO get(long id);

    Long create(UserCreateReqVO req);

    void update(UserUpdateReqVO req);

    void delete(long id);

    void status(UserStatusReqVO req);

    void reset(UserResetReqVO req);

    ProfileRespVO profile();

    void edit(ProfileUpdateReqVO req);

    void password(PasswordUpdateReqVO req);
}
