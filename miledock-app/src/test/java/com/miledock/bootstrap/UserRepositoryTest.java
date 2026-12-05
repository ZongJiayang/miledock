package com.miledock.bootstrap;

import com.miledock.domain.identity.model.User;
import com.miledock.domain.identity.repository.UserRepository;
import com.miledock.types.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import static org.junit.jupiter.api.Assertions.*;

/** 通过真实数据库验证版本约束：重复禁用不递增版本，过期快照不能覆盖新状态。 */
@SpringBootTest
@org.springframework.test.context.ActiveProfiles("test")
@org.springframework.transaction.annotation.Transactional
class UserRepositoryTest {
    @Autowired UserRepository repository;

    @Autowired com.miledock.application.identity.UserApplicationService users;

    @Test void repeatedDisableKeepsStoredVersion() {
        var id = users.create("retry_user", "重复禁用").id();
        users.disable(id);
        users.disable(id);
        assertEquals(1L, repository.findById(id).orElseThrow().version());
    }

    @Test void staleWriteCannotOverwriteNewState() {
        User original = User.create("concurrent_user", "并发用户");
        repository.add(original);
        User first = repository.findById(original.id()).orElseThrow();
        User stale = repository.findById(original.id()).orElseThrow();
        first.disable();
        repository.save(first);
        BusinessException error = assertThrows(BusinessException.class, () -> repository.save(stale));
        assertEquals("USER_CONFLICT", error.code());
        assertEquals("DISABLED", repository.findById(original.id()).orElseThrow().status().name());
    }
}
