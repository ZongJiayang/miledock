package com.miledock.module.appbackend.controller.client.data.vo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.JsonNode;

/** 保存接口草稿请求。 */
public record AppDataEndpointSaveReqVO(
        // 应用中心的关联编码，最多 64 个字符。
        @NotBlank(message = "应用编码不能为空")
        @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9_-]{0,63}", message = "应用编码格式不正确") String centerCode,
        // 兼容旧应用记录时使用的显示名称，可省略。
        @Size(max = 128, message = "应用名称最多 128 个字符") String appName,
        // 同一应用内唯一的接口标识。
        @NotBlank(message = "请输入接口标识")
        @Pattern(regexp = "[a-z][A-Za-z0-9]{0,47}",
                message = "接口标识须以小写英文字母开头，仅含英文字母和数字，最多 48 个字符") String endpointCode,
        // 在接口配置页中显示的名称。
        @NotBlank(message = "请输入接口名称") @Size(max = 80, message = "接口名称最多 80 个字符") String name,
        // 已导入的关联虚拟表编码。
        @NotBlank(message = "请选择关联数据表")
        @Pattern(regexp = "[a-z][A-Za-z0-9]{0,47}", message = "数据表标识格式不正确") String tableCode,
        // 草稿执行的单一数据操作。
        @NotBlank(message = "请选择操作类型")
        @Pattern(regexp = "INSERT_MANY|FIND|UPDATE|DELETE|AGGREGATE", message = "不支持的操作类型") String op,
        // 由操作类型和数据表 Schema 决定的 JSON 配置。
        JsonNode config) {}
