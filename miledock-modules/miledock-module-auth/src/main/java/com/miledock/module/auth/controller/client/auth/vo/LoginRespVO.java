package com.miledock.module.auth.controller.client.auth.vo;

import io.swagger.v3.oas.annotations.media.Schema;

/** 登录接口签发的访问令牌。 */
public record LoginRespVO(
        @Schema(description = "访问令牌") String token,
        @Schema(description = "有效期，单位秒") long expiresIn) {
    @Override
    public String toString() {
        return "LoginRespVO[expiresIn=" + expiresIn + "]";
    }
}
