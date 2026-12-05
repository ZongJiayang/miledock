package com.miledock.domain.identity.repository;

import com.miledock.domain.identity.model.User;
import java.util.Optional;
import java.util.UUID;

/** 业务用户的存储契约，新增时保证用户名唯一，保存时检查读取到的版本。 */
public interface UserRepository {
    Optional<User> findById(UUID id);
    void add(User user);
    /** 基于用户快照的版本保存状态；版本不匹配时报告写入冲突。 */
    void save(User user);
}
