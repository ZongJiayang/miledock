package com.miledock.module.auth.controller.admin.app.vo;

import com.miledock.framework.common.enums.CommonStatusEnum;
import com.miledock.module.auth.enums.LoginAuthType;
import com.miledock.module.auth.enums.LoginIdentityType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.Set;

/** 新增或修改应用内的登录策略。 */
public record AppLoginPolicyReqVO(
        @Schema(description = "应用主键") @Positive long appId,
        @Schema(description = "应用内策略编码") @NotBlank @Pattern(regexp = "[a-z][a-z0-9-]{0,63}") String code,
        @Schema(description = "登录方式名称") @NotBlank @Size(max = 128) String name,
        @Schema(description = "认证方式，支持 PASSWORD、OTP、LARK、TUJI") @NotNull LoginAuthType authType,
        @Schema(description = "应用登记的业务身份来源") @NotBlank @Size(max = 64) String subjectSource,
        @Schema(description = "应用登记的业务身份命名空间") @NotBlank @Size(max = 64) String subjectScope,
        @Schema(description = "应用登记的业务身份类型") @NotBlank @Size(max = 32) String subjectType,
        @Schema(description = "允许使用的登录标识类型") @NotEmpty Set<@NotNull LoginIdentityType> identityTypes,
        @Schema(description = "访问令牌有效期，单位秒") @Positive int accessTokenTtl,
        @Schema(description = "刷新会话总有效期，单位秒") @Positive int refreshTokenTtl,
        @Schema(description = "策略启停状态") @NotNull CommonStatusEnum status) {}
