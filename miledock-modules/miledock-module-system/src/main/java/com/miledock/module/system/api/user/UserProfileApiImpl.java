package com.miledock.module.system.api.user;

import com.miledock.module.system.api.user.dto.UserBriefDTO;
import com.miledock.module.system.dal.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 平台用户信息查询入口实现。 */
@Component
@RequiredArgsConstructor
public class UserProfileApiImpl implements UserProfileApi {
    private final SysUserMapper users;

    @Override
    public Map<Long, UserBriefDTO> mapBriefUsers(Collection<Long> userIds) {
        List<Long> distinctIds = userIds == null ? List.of()
                : userIds.stream().filter(id -> id != null && id > 0).distinct().toList();
        Map<Long, UserBriefDTO> result = new LinkedHashMap<>();
        if (distinctIds.isEmpty()) return result;
        for (UserBriefDTO user : users.listBriefByIds(distinctIds)) {
            if (user != null && user.id() != null) result.put(user.id(), user);
        }
        return result;
    }
}
