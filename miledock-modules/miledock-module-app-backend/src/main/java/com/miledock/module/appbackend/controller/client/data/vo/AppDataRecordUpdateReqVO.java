package com.miledock.module.appbackend.controller.client.data.vo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import tools.jackson.databind.JsonNode;

/** 管理端预览页编辑数据记录的请求，data 为完整业务数据正文。 */
public record AppDataRecordUpdateReqVO(
        @NotBlank @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9_-]{0,63}") String centerCode,
        @NotBlank @Pattern(regexp = "[a-z][A-Za-z0-9]{0,47}") String tableCode,
        @Pattern(regexp = "TEST|PROD") String env,
        @NotBlank @Pattern(regexp = "[1-9][0-9]{0,18}") String id,
        @NotNull JsonNode data) {}
