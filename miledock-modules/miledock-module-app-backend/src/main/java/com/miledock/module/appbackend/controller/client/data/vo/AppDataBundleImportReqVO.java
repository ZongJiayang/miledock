package com.miledock.module.appbackend.controller.client.data.vo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 从 AI 连接导入应用级数据配置。 */
public record AppDataBundleImportReqVO(
        // 当前应用中心编码，由页面填写。
        @NotBlank @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9_-]{0,63}") String centerCode,
        // 应用显示名称，用于兼容历史应用登记。
        @Size(max = 128) String appName,
        // 原始 JSON 文本，避免浏览器转换大整数和高精度小数。
        @NotBlank @Size(max = 524288) String bundleJson) {}
