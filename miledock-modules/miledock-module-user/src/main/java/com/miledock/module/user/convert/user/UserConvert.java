package com.miledock.module.user.convert.user;

import com.miledock.module.user.api.user.dto.UserRespDTO;
import com.miledock.module.user.controller.admin.user.vo.UserRespVO;
import com.miledock.module.user.controller.client.profile.vo.ProfileRespVO;

import org.mapstruct.Mapper;

/** 过滤跨模块敏感字段。 */
@Mapper(componentModel = "spring")
public interface UserConvert {
    ProfileRespVO profile(UserRespVO source);

    UserRespDTO dto(UserRespVO source);
}
