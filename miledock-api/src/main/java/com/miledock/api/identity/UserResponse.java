package com.miledock.api.identity;

import java.util.UUID;
public record UserResponse(UUID id, String username, String displayName, String status) {}
