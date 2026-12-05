package com.miledock.domain.identity;

import com.miledock.domain.identity.model.*;
import com.miledock.types.exception.BusinessException;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** 在领域层验证用户的初始状态、重复禁用行为和用户名约束。 */
class UserTest {
    @Test void newUserIsEnabledAndDisableIsIdempotent() {
        User user = User.create("alice", "Alice");
        assertEquals(UserStatus.ENABLED, user.status());
        user.disable(); user.disable();
        assertEquals(UserStatus.DISABLED, user.status());
    }
    @Test void rejectsInvalidUsername() {
        assertThrows(BusinessException.class, () -> User.create("!", "Alice"));
    }
}
