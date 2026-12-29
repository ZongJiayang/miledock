package com.miledock.module.auth.controller.client.auth.vo;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 平台用户名注册请求。密码仅在服务端内存中经哈希后传入 md_register，禁止明文落库或透传数据库函数。
 *
 * @param username 登录用户名，与登录规则一致
 * @param password 注册密码，明文仅请求期存在，服务端立即哈希
 * @param displayName 展示名称，可为空，缺省由数据库函数生成
 */
public record RegisterReqVO(
        @Schema(description = "登录用户名")
        @Pattern(regexp = "[a-zA-Z0-9_.-]{3,64}") String username,
        @Schema(description = "注册密码", accessMode = Schema.AccessMode.WRITE_ONLY)
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
        @Size(min = 12, max = 128) String password,
        @Schema(description = "展示名称")
        @Size(max = 64) String displayName) {

    @Override
    public String toString() {
        return "RegisterReqVO[username=" + username + "]";
    }
}
