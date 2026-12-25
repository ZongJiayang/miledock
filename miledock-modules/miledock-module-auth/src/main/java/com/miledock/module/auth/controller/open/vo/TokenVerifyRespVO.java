package com.miledock.module.auth.controller.open.vo;

import io.swagger.v3.oas.annotations.media.Schema;

/** 验票通过后返回的可信账号与业务身份。 */
public record TokenVerifyRespVO(
        @Schema(description = "目标应用编码") String appCode,
        @Schema(description = "统一账号主键") long accountId,
        @Schema(description = "账号身份关联主键") long accountSubjectId,
        @Schema(description = "业务身份来源") String subjectSource,
        @Schema(description = "业务命名空间") String subjectScope,
        @Schema(description = "业务身份类型") String subjectType,
        @Schema(description = "业务系统主键") String subjectId) {}
