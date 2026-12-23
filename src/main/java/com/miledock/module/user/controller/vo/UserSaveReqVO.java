package com.miledock.module.user.controller.vo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UserSaveReqVO(@NotBlank @Size(max = 32) String username,
                            @NotBlank @Size(max = 64) String displayName) {}
