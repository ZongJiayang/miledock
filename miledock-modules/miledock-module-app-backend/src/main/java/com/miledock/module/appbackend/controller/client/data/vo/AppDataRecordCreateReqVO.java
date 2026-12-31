package com.miledock.module.appbackend.controller.client.data.vo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import tools.jackson.databind.JsonNode;

/** 管理端预览页新增数据记录的请求，环境仅允许 TEST / PROD。 */
public record AppDataRecordCreateReqVO(
        @NotBlank @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9_-]{0,63}") String centerCode,
        @NotBlank @Pattern(regexp = "[a-z][A-Za-z0-9]{0,47}") String tableCode,
        @Pattern(regexp = "TEST|PROD") String env,
        @NotNull JsonNode data) {}
