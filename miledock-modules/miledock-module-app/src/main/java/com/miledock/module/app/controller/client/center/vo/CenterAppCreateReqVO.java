package com.miledock.module.app.controller.client.center.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 新建应用时由用户填写的卡片信息。 */
public record CenterAppCreateReqVO(
        @Schema(description = "应用名称，最多 64 个字符")
        @NotBlank @Size(max = 64) @Pattern(regexp = "[^<>\\p{Cc}\\p{Cf}]+") String name,
        @Schema(description = "应用描述，最多 512 个字符，可省略")
        @Size(max = 512) String description,
        @Schema(description = "内置图标及背景色，或自定义 PNG 图标")
        @NotNull @Valid Appearance appearance) {

    /** 两种图标共用的请求结构，各类型的必填字段由服务层校验。 */
    public record Appearance(
            @Schema(description = "图标类型，取值为 symbol 或 image")
            @NotNull @Pattern(regexp = "symbol|image") String type,
            @Schema(description = "内置图标标识，仅 symbol 使用")
            @Size(max = 24) String icon,
            @Schema(description = "六位十六进制背景色，仅 symbol 使用")
            @Size(max = 7) String background,
            @Schema(description = "128 像素 PNG 的 Base64 数据 URL，仅 image 使用，最多 90000 字符")
            @Size(max = 90000) String src) {}
}
