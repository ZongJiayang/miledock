package com.miledock.module.appbackend.controller.client.data.vo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.JsonNode;

/** 保存接口草稿请求。 */
public record AppDataEndpointSaveReqVO(
        @NotBlank @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9_-]{0,63}") String centerCode,
        @Size(max = 128) String appName,
        @NotBlank @Pattern(regexp = "[a-z][A-Za-z0-9]{0,47}") String endpointCode,
        @NotBlank @Size(max = 80) String name,
        @NotBlank @Pattern(regexp = "[a-z][A-Za-z0-9]{0,47}") String tableCode,
        @NotBlank @Pattern(regexp = "INSERT_MANY|FIND|UPDATE|DELETE|AGGREGATE") String op,
        JsonNode config) {}
