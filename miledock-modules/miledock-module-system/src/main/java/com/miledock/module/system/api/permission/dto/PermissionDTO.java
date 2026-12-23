package com.miledock.module.system.api.permission.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** 有效角色权限。 */
@Schema(description = "有效角色权限")
public record PermissionDTO(
        @Schema(description = "角色编码") List<String> roles,
        @Schema(description = "权限标识") List<String> permissions) {}
