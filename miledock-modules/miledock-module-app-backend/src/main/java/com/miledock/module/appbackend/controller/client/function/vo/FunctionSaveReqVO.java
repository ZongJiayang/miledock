package com.miledock.module.appbackend.controller.client.function.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 保存指定函数的 JavaScript 草稿。 */
public record FunctionSaveReqVO(
        @Schema(description = "应用中心编码") @NotBlank @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9_-]{0,63}") String centerCode,
        @Schema(description = "函数标识") @NotBlank @Pattern(regexp = "[a-z][A-Za-z0-9]{0,47}") String functionCode,
        @Schema(description = "JavaScript 源码") @NotBlank @Size(max = 32768) String source) {}
