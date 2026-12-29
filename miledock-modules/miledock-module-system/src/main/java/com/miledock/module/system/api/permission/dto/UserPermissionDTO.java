package com.miledock.module.system.api.permission.dto;

import java.util.List;

/** 用户有效角色与权限编码集合。 */
public record UserPermissionDTO(List<String> roleCodes, List<String> permissionCodes) {}
