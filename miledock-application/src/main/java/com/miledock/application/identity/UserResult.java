package com.miledock.application.identity;

import com.miledock.domain.identity.model.User;
import java.util.UUID;

/** 用户用例返回的资料快照，供入口层组装响应。 */
public record UserResult(UUID id, String username, String displayName, String status) {
    public static UserResult from(User user) {
        return new UserResult(user.id(), user.username(), user.displayName(), user.status().name());
    }
}
