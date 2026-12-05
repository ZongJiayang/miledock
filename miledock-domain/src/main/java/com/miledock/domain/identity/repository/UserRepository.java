package com.miledock.domain.identity.repository;

import com.miledock.domain.identity.model.User;
import java.util.Optional;
import java.util.UUID;
public interface UserRepository {
    Optional<User> findById(UUID id);
    void add(User user);
    void save(User user);
}
