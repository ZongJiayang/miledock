package com.miledock.module.auth.controller.client.auth.vo;

import com.miledock.module.auth.enums.LoginIdentityType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** 准备验证码或第三方授权，不在此步骤创建登录会话。 */
@Getter
@Setter
public class LoginChallengeReqVO {

    @Schema(description = "应用编码，默认 MILEDOCK")
    @Pattern(regexp = "[A-Za-z][A-Za-z0-9_-]{0,63}")
    private String appCode;

    @Schema(description = "应用中的验证码或第三方策略编码")
    @NotBlank
    @Pattern(regexp = "[A-Za-z][A-Za-z0-9_-]{0,63}")
    private String policyCode;

    @Schema(description = "验证码收件标识类型，EMAIL 或 PHONE")
    private LoginIdentityType identityType;

    @Schema(description = "验证码收件邮箱或带国际区号的手机号")
    @Size(max = 256)
    private String identifier;
}
