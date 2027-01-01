package com.miledock.module.app.controller.client.center.vo;

import com.miledock.module.app.controller.client.center.vo.CenterAppCreateReqVO.Appearance;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 保存应用概览中的可编辑资料，应用编码仅用于定位记录。 */
public record CenterAppUpdateReqVO(
        @Schema(description = "应用中心编码，最多 64 个字符")
        @NotBlank @Size(max = 64) String appCode,
        @Schema(description = "应用名称，最多 64 个字符")
        @NotBlank @Size(max = 64) @Pattern(regexp = "[^<>\\p{Cc}\\p{Cf}]+") String name,
        @Schema(description = "应用简介，最多 512 个字符，留空清除")
        @Size(max = 512) String description,
        @Schema(description = "与创建时相同的图标配置，省略时保留当前图标")
        @Valid Appearance appearance) {}
