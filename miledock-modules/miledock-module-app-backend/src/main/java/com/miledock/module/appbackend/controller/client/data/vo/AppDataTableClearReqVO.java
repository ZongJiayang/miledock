package com.miledock.module.appbackend.controller.client.data.vo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** 清空指定虚拟表 TEST 数据的请求，环境不允许由客户端指定。 */
public record AppDataTableClearReqVO(
        @NotBlank @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9_-]{0,63}") String centerCode,
        @NotBlank @Pattern(regexp = "[a-z][A-Za-z0-9]{0,47}") String tableCode) {}
