package com.miledock.application.identity;

import com.miledock.domain.identity.model.User;
import com.miledock.domain.identity.repository.UserRepository;
import com.miledock.types.exception.BusinessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.UUID;

/** 在事务内编排业务用户的创建、查询和禁用，由领域对象决定是否发生状态变化。 */
@Service
public class UserApplicationService {
    private final UserRepository repository;
    public UserApplicationService(UserRepository repository) { this.repository = repository; }
    @Transactional
    public UserResult create(String username, String displayName) {
        User user = User.create(username, displayName);
        repository.add(user);
        return UserResult.from(user);
    }
    @Transactional(readOnly = true)
    public UserResult get(UUID id) { return UserResult.from(load(id)); }
    @Transactional
    public UserResult disable(UUID id) {
        User user = load(id);
        if (user.disable()) repository.save(user);
        return UserResult.from(user);
    }
    private User load(UUID id) {
        return repository.findById(id).orElseThrow(() -> new BusinessException("USER_NOT_FOUND", "用户不存在"));
    }
}
