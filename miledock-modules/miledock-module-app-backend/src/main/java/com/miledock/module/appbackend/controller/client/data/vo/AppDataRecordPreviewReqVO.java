package com.miledock.module.appbackend.controller.client.data.vo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** 数据预览查询请求，环境由服务端参数决定但仅允许 TEST / PROD。 */
public record AppDataRecordPreviewReqVO(
        @NotBlank @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9_-]{0,63}") String centerCode,
        @NotBlank @Pattern(regexp = "[a-z][A-Za-z0-9]{0,47}") String tableCode,
        @Pattern(regexp = "TEST|PROD") String env,
        Integer page,
        Integer pageSize) {}
