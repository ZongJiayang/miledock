package com.miledock.module.auth.controller.client.auth.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** 使用仍有效的刷新令牌续签会话。 */
public record RefreshTokenReqVO(
        @Schema(description = "应用编码，默认 MILEDOCK")
        @Pattern(regexp = "[A-Za-z][A-Za-z0-9_-]{0,63}") String appCode,
        @Schema(description = "刷新令牌")
        @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{43}") String refreshToken) {

    @Override
    public String toString() {
        return "RefreshTokenReqVO[appCode=" + appCode + "]";
    }
}
