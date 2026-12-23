package com.miledock.module.user.controller.client.profile.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/** 修改本人资料。 */
@Schema(description = "修改本人资料")
public record ProfileUpdateReqVO(
        @Schema(description = "昵称") @NotBlank @Size(max = 64) String nickname,
        @Schema(description = "头像") @Size(max = 512) String avatar,
        @Schema(description = "性别") @Size(max = 16) String gender,
        @Schema(description = "生日") @PastOrPresent LocalDate birthday,
        @Schema(description = "简介") @Size(max = 500) String introduction,
        @Schema(description = "网站") @Size(max = 512) String website) {}
