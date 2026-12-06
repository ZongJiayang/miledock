package com.miledock.application.identity;

import com.miledock.domain.identity.model.User;
import java.util.UUID;

/** 用户用例返回的资料快照，供入口层组装响应。 */
public record UserResult(UUID id, String username, String displayName, String status) {
    /**
     * 提取用户的对外资料，供用例返回。
     * @param user 已加载或刚创建的业务用户
     * @return 当前资料的不可变快照
     */
    public static UserResult from(User user) {
        return new UserResult(user.id(), user.username(), user.displayName(), user.status().name());
    }
}
