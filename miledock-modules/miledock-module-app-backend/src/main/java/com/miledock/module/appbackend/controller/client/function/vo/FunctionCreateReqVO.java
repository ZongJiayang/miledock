package com.miledock.module.appbackend.controller.client.function.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 在当前账号的应用下创建 JavaScript 函数。 */
public record FunctionCreateReqVO(
        @Schema(description = "应用中心编码") @NotBlank @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9_-]{0,63}") String centerCode,
        @Schema(description = "本机应用名称，首次创建服务端应用时使用") @NotBlank @Size(max = 128) String appName,
        @Schema(description = "函数标识") @NotBlank @Pattern(regexp = "[a-z][A-Za-z0-9]{0,47}") String functionCode,
        @Schema(description = "函数名称") @NotBlank @Size(max = 80) String name) {}
