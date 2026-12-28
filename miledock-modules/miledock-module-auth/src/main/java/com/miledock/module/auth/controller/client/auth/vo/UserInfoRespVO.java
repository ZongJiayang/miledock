package com.miledock.module.auth.controller.client.auth.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;

/** 当前登录账号与业务身份信息。 */
@Getter
@AllArgsConstructor
public class UserInfoRespVO {

    @Schema(description = "统一账号主键")
    private final long accountId;

    @Schema(description = "账号身份关联主键")
    private final long accountSubjectId;

    @Schema(description = "业务身份来源")
    private final String subjectSource;

    @Schema(description = "业务命名空间")
    private final String subjectScope;

    @Schema(description = "业务身份类型")
    private final String subjectType;

    @Schema(description = "业务系统主键")
    private final String subjectId;
}
