package com.miledock.module.app.controller.admin.defaulttag.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** 编辑默认标签的请求体，整条覆盖名称、网址、图标、底色、分组、排序与是否展示。 */
public record DefaultTagUpdateReqVO(
        @Schema(description = "默认标签主键")
        @NotNull @Positive Long id,
        @Schema(description = "标签名称，最多 40 个字符")
        @NotBlank @Size(max = 40) String name,
        @Schema(description = "跳转网址，仅支持 http 或 https")
        @NotBlank @Size(max = 500) String url,
        @Schema(description = "网站图标地址或图片 Data URL，最多 120000 字符，留空清除")
        @Size(max = 120000) String icon,
        @Schema(description = "图标底色，六位十六进制颜色，留空清除")
        @Size(max = 7) String color,
        @Schema(description = "分组名称，最多 20 个字符，留空清除")
        @Size(max = 20) String groupName,
        @Schema(description = "排序值，0 到 9999，越小越靠前")
        @Min(0) @Max(9999) Integer sort,
        @Schema(description = "是否展示：为 true 时在未登录或首次登录进入我的空间时展示，省略时保持原值")
        Boolean visible) {}
