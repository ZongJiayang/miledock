package com.miledock.module.appbackend.controller.client.data.vo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.JsonNode;

/** HTML 应用调用已发布接口的请求，appCode 必须由外层受信任运行环境注入。 */
public record AppDataInvokeReqVO(
        @NotBlank @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9_-]{0,63}") String appCode,
        @NotBlank @Pattern(regexp = "[a-z][A-Za-z0-9]{0,47}") String endpointCode,
        JsonNode data) {}
