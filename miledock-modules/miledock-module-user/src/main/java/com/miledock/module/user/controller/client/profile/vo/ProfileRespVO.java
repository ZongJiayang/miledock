package com.miledock.module.user.controller.client.profile.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.time.OffsetDateTime;

/** 本人资料。 */
@Schema(description = "本人资料")
public record ProfileRespVO(
        @Schema(description = "用户编号") Long id,
        @Schema(description = "业务标识") String code,
        @Schema(description = "用户名") String username,
        @Schema(description = "昵称") String nickname,
        @Schema(description = "头像") String avatar,
        @Schema(description = "性别") String gender,
        @Schema(description = "生日") LocalDate birthday,
        @Schema(description = "简介") String introduction,
        @Schema(description = "网站") String website,
        @Schema(description = "上次登录时间") OffsetDateTime lastLoginTime) {}
