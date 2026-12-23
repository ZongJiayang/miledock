package com.miledock.module.user.domain.query;

import com.miledock.module.user.domain.UserStatus;

public record UserQuery(String username, UserStatus status) {}
