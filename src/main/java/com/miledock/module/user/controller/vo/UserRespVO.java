package com.miledock.module.user.controller.vo;

import com.miledock.module.user.domain.User;
import com.miledock.module.user.domain.UserStatus;
import java.util.UUID;

public record UserRespVO(UUID id, String username, String displayName, UserStatus status) {
    public static UserRespVO from(User user) {
        return new UserRespVO(user.id(), user.username(), user.displayName(), user.status());
    }
}
