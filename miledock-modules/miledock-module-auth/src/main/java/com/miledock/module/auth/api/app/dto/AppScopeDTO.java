package com.miledock.module.auth.api.app.dto;

/** 应用会话所需的应用主键、编码和会话版本。 */
public record AppScopeDTO(long id, String appCode, long sessionVersion) {}
