package com.miledock.module.appbackend.controller.client.data.vo;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** 基于历史版本创建新发布版本的请求。 */
public record AppDataEndpointRollbackReqVO(
        @NotBlank @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9_-]{0,63}") String centerCode,
        @NotBlank @Pattern(regexp = "[a-z][A-Za-z0-9]{0,47}") String endpointCode,
        @NotNull @Min(1) Integer version) {}
