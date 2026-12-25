package com.miledock.module.auth.controller.client.auth.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;

/** 登录或续签时签发的令牌。 */
@Getter
@AllArgsConstructor
public class LoginRespVO {

    @Schema(description = "访问令牌")
    private final String token;

    @Schema(description = "访问令牌有效期，单位秒")
    private final long expiresIn;

    @Schema(description = "一次性刷新令牌")
    private final String refreshToken;

    @Schema(description = "刷新会话剩余有效期，单位秒")
    private final long refreshExpiresIn;

    @Override
    public String toString() {
        return "LoginRespVO[expiresIn=" + expiresIn + "]";
    }
}
