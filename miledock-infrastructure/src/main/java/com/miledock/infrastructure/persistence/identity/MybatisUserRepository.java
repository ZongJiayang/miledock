package com.miledock.infrastructure.persistence.identity;

import com.miledock.domain.identity.model.User;
import com.miledock.domain.identity.repository.UserRepository;
import com.miledock.types.exception.BusinessException;
import org.springframework.stereotype.Repository;
import java.util.Optional;
import java.util.UUID;

/** 将领域仓储操作映射到 PostgreSQL，并根据写入行数区分用户名冲突与版本冲突。 */
@Repository
public class MybatisUserRepository implements UserRepository {
    private final UserMapper mapper;

    public MybatisUserRepository(UserMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public Optional<User> findById(UUID id) {
        return Optional.ofNullable(mapper.selectById(id.toString())).map(UserRow::toDomain);
    }

    @Override
    public void add(User user) {
        if (mapper.insertNew(user.id().toString(), user.username(), user.displayName(),
                             user.status(), user.version()) == 0) {
            throw new BusinessException("USERNAME_EXISTS", "用户名已存在");
        }
    }

    @Override
    public void save(User user) {
        if (mapper.saveVersion(user.id().toString(), user.status(), user.version()) != 1) {
            throw new BusinessException("USER_CONFLICT", "用户已被修改，请重试");
        }
    }
}
