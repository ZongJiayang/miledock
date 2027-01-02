package com.miledock.module.system.api.user;

import com.miledock.module.system.api.user.dto.UserBriefDTO;

import java.util.Collection;
import java.util.Map;

/** 供其他模块按用户主键批量查询账号展示信息。 */
public interface UserProfileApi {
    /**
     * 批量查询未删除的平台用户简要信息，返回以用户主键为键的映射。
     * 不存在或已删除的用户不会出现在结果中。
     */
    Map<Long, UserBriefDTO> mapBriefUsers(Collection<Long> userIds);
}
