package com.miledock.module.auth.controller.client.auth.vo;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 平台注册结果。
 *
 * @param userId 新建平台用户主键（sys_user.id）
 */
public record RegisterRespVO(
        @Schema(description = "新建平台用户主键") long userId) {}
