package com.miledock.module.auth.controller.client.auth.vo;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.miledock.module.auth.enums.LoginIdentityType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** 统一登录请求，由应用策略选择认证方式。 */
@Getter
@Setter
public class LoginReqVO {

    @Schema(description = "应用编码，默认 MILEDOCK")
    @Pattern(regexp = "[A-Za-z][A-Za-z0-9_-]{0,63}")
    private String appCode;

    @Schema(description = "应用内策略编码，默认 PASSWORD")
    @Pattern(regexp = "[A-Za-z][A-Za-z0-9_-]{0,63}")
    private String policyCode;

    @Schema(description = "用户名")
    @Pattern(regexp = "[a-zA-Z0-9_.-]{3,64}")
    private String username;

    @Schema(description = "登录密码", accessMode = Schema.AccessMode.WRITE_ONLY)
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @Size(max = 128)
    private String password;

    @Schema(description = "验证码标识类型，EMAIL 或 PHONE")
    private LoginIdentityType identityType;

    @Schema(description = "验证码收件邮箱或手机号码")
    @Size(max = 256)
    private String identifier;

    @Schema(description = "验证码或第三方流程的挑战标识")
    @Pattern(regexp = "[A-Za-z0-9_-]{43}")
    private String challengeId;

    @Schema(description = "收到的六位验证码", accessMode = Schema.AccessMode.WRITE_ONLY)
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @Pattern(regexp = "[0-9]{6}")
    private String verificationCode;

    @Schema(description = "第三方回调授权码", accessMode = Schema.AccessMode.WRITE_ONLY)
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @Size(max = 2048)
    private String authorizationCode;

    @Schema(description = "第三方回调状态值")
    @Pattern(regexp = "[A-Za-z0-9_-]{43}")
    private String state;

    @Override
    public String toString() {
        return "LoginReqVO[appCode=" + appCode + ", policyCode=" + policyCode + "]";
    }
}
