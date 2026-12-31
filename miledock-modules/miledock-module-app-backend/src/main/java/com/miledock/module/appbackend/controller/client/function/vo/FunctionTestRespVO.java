package com.miledock.module.appbackend.controller.client.function.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import tools.jackson.databind.JsonNode;

/** 一次草稿调试的结果。 */
public record FunctionTestRespVO(
        @Schema(description = "函数是否成功") boolean success,
        @Schema(description = "函数返回的 JSON 值") JsonNode result,
        @Schema(description = "调试错误摘要") String error,
        @Schema(description = "包含执行环境启动的调用耗时，单位毫秒") long elapsedMs) {}
