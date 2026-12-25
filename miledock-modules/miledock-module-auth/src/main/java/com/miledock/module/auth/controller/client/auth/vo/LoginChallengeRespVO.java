package com.miledock.module.auth.controller.client.auth.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;

/** 临时挑战及第三方授权入口。 */
@Getter
@AllArgsConstructor
public class LoginChallengeRespVO {

    @Schema(description = "本次挑战标识，第三方登录时保留在当前客户端会话")
    private final String challengeId;

    @Schema(description = "有效期，单位秒")
    private final long expiresIn;

    @Schema(description = "第三方授权状态值")
    private final String state;

    @Schema(description = "第三方授权地址，验证码场景为空")
    private final String authorizationUrl;

    @Override
    public String toString() {
        return "LoginChallengeRespVO[expiresIn=" + expiresIn + "]";
    }
}
