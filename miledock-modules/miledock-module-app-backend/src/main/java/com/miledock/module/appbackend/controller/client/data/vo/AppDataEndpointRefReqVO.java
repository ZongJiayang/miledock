package com.miledock.module.appbackend.controller.client.data.vo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** 通过应用中心编码与接口标识定位单个接口的请求（发布、禁用等）。 */
public record AppDataEndpointRefReqVO(
        @NotBlank @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9_-]{0,63}") String centerCode,
        @NotBlank @Pattern(regexp = "[a-z][A-Za-z0-9]{0,47}") String endpointCode) {}
