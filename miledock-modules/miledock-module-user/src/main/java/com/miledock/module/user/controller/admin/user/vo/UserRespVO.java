package com.miledock.module.user.controller.admin.user.vo;

import com.miledock.framework.common.enums.CommonStatusEnum;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.time.OffsetDateTime;

/** 用户资料。 */
@Schema(description = "用户资料")
public record UserRespVO(
        @Schema(description = "用户编号") Long id,
        @Schema(description = "稳定标识") String code,
        @Schema(description = "昵称") String nickname,
        @Schema(description = "头像") String avatar,
        @Schema(description = "状态") CommonStatusEnum status,
        @Schema(description = "备注") String remark,
        @Schema(description = "创建时间") OffsetDateTime createTime,
        @Schema(description = "上次登录时间") OffsetDateTime lastLoginTime,
        @Schema(description = "用户名") String username,
        @Schema(description = "性别") String gender,
        @Schema(description = "生日") LocalDate birthday,
        @Schema(description = "个人简介") String introduction,
        @Schema(description = "网站") String website) {}
