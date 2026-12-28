package com.miledock.module.auth.controller.admin.app.vo;

import com.miledock.framework.common.enums.CommonStatusEnum;
import com.miledock.module.auth.enums.LoginAuthType;
import com.miledock.module.auth.enums.LoginIdentityType;
import io.swagger.v3.oas.annotations.media.Schema;

/** 应用登录策略详情。 */
public record AppLoginPolicyRespVO(
        @Schema(description = "应用内策略编码") String code,
        @Schema(description = "登录方式名称") String name,
        @Schema(description = "认证方式") LoginAuthType authType,
        @Schema(description = "允许使用的登录标识类型") LoginIdentityType identityType,
        @Schema(description = "是否允许应用管理员调整") boolean configurable,
        @Schema(description = "访问令牌有效期，单位秒") int accessTokenTtl,
        @Schema(description = "刷新会话总有效期，单位秒") int refreshTokenTtl,
        @Schema(description = "策略启停状态") CommonStatusEnum status) {}
