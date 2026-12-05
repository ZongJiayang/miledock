package com.miledock.application.identity;

import com.miledock.domain.identity.model.User;
import java.util.UUID;
public record UserResult(UUID id, String username, String displayName, String status) {
    public static UserResult from(User user) {
        return new UserResult(user.id(), user.username(), user.displayName(), user.status().name());
    }
}
