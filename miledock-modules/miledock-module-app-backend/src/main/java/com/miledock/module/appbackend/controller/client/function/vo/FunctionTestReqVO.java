package com.miledock.module.appbackend.controller.client.function.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import tools.jackson.databind.JsonNode;

/** 使用 JSON 对象测试指定函数已保存的草稿。 */
public record FunctionTestReqVO(
        @Schema(description = "应用中心编码") @NotBlank @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9_-]{0,63}") String centerCode,
        @Schema(description = "函数标识") @NotBlank @Pattern(regexp = "[a-z][A-Za-z0-9]{0,47}") String functionCode,
        @Schema(description = "传给 handler 的 JSON 对象") @NotNull JsonNode event) {}
