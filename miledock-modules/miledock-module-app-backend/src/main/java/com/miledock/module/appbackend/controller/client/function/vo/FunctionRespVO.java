package com.miledock.module.appbackend.controller.client.function.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

/** 函数基本信息及草稿源码。 */
public record FunctionRespVO(
        @Schema(description = "函数标识") String functionCode,
        @Schema(description = "函数名称") String name,
        @Schema(description = "最后保存时间") OffsetDateTime updateTime,
        @JsonInclude(JsonInclude.Include.NON_NULL)
        @Schema(description = "草稿源码，列表不返回") String source) {}
