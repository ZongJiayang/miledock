package com.miledock.module.appbackend.controller.client.data.vo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** 仅以应用中心编码定位应用的请求（查询总开关、一键发布全部草稿）。 */
public record AppDataEndpointsRefReqVO(
        @NotBlank @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9_-]{0,63}") String centerCode) {}
