package com.miledock.api.identity;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
public record CreateUserRequest(
    @NotBlank @Pattern(regexp = "[a-zA-Z0-9_]{3,32}") String username,
    @NotBlank @Size(max = 64) String displayName) {}
