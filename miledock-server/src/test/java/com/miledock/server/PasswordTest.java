package com.miledock.server;

import static org.junit.jupiter.api.Assertions.*;

import com.miledock.module.user.framework.PasswordHasher;

import org.junit.jupiter.api.Test;

/** 验证密码独立盐、校验和未知账号分支。 */
class PasswordTest {
    private final PasswordHasher hash = new PasswordHasher();

    @Test
    void randomSalt() {
        String value = "test-random-salt";
        String one = hash.hash(value);
        assertNotEquals(value, one);
        assertNotEquals(one, hash.hash(value));
        assertTrue(hash.matches(value, one));
    }

    @Test
    void rejectsWrongAndMissing() {
        assertFalse(hash.matches("invalid", hash.hash("different")));
        assertFalse(hash.matches("invalid", null));
    }
}
