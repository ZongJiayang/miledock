package com.miledock.module.appbackend.controller.client.data.vo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/** 管理端预览页删除数据记录的请求，一次最多删除 50 条。 */
public record AppDataRecordDeleteReqVO(
        @NotBlank @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9_-]{0,63}") String centerCode,
        @NotBlank @Pattern(regexp = "[a-z][A-Za-z0-9]{0,47}") String tableCode,
        @Pattern(regexp = "TEST|PROD") String env,
        @NotEmpty @Size(max = 50) List<String> ids) {}
