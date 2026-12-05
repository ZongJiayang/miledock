package com.miledock.infrastructure.persistence.identity;

import com.miledock.domain.identity.model.*;
import com.miledock.domain.identity.repository.UserRepository;
import com.miledock.types.exception.BusinessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;
import java.util.Optional;
import java.util.UUID;

@Repository
public class JdbcUserRepository implements UserRepository {
    private final JdbcTemplate jdbc;
    public JdbcUserRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    @Override
    public Optional<User> findById(UUID id) {
        return jdbc.query("SELECT id, username, display_name, status, version FROM md_user WHERE id = ?",
            (rs, row) -> User.restore(UUID.fromString(rs.getString("id")), rs.getString("username"),
                rs.getString("display_name"), UserStatus.valueOf(rs.getString("status")), rs.getLong("version")),
            id.toString()).stream().findFirst();
    }
    @Override
    public void add(User user) {
        try {
            jdbc.update("INSERT INTO md_user(id, username, display_name, status, version) VALUES (?, ?, ?, ?, ?)",
                user.id().toString(), user.username(), user.displayName(), user.status().name(), user.version());
        } catch (DuplicateKeyException e) {
            throw new BusinessException("USERNAME_EXISTS", "用户名已存在");
        }
    }
    @Override
    public void save(User user) {
        int updated = jdbc.update("UPDATE md_user SET display_name = ?, status = ?, version = version + 1 WHERE id = ? AND version = ?",
            user.displayName(), user.status().name(), user.id().toString(), user.version());
        if (updated != 1) throw new BusinessException("USER_CONFLICT", "用户已被修改，请重试");
    }
}
