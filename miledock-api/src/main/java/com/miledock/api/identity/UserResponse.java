package com.miledock.api.identity;

import java.util.UUID;

/** 对外提供的用户资料视图，其中 status 表示业务用户状态。 */
public record UserResponse(UUID id, String username, String displayName, String status) {}
