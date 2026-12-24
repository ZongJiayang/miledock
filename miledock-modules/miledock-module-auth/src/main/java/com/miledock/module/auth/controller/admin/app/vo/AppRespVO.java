package com.miledock.module.auth.controller.admin.app.vo;

import com.miledock.framework.common.enums.CommonStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

/** 应用登记及接入状态。 */
public record AppRespVO(
        @Schema(description = "应用主键") long id,
        @Schema(description = "应用编码") String appCode,
        @Schema(description = "应用名称") String name,
        @Schema(description = "应用说明") String description,
        @Schema(description = "应用状态") CommonStatusEnum status,
        @Schema(description = "是否内置应用") boolean builtin,
        @Schema(description = "是否已绑定服务端路由") boolean bound,
        @Schema(description = "创建时间") OffsetDateTime createTime,
        @Schema(description = "更新时间") OffsetDateTime updateTime) {}
