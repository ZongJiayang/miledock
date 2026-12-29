package com.miledock.module.auth.controller.admin.app.vo;

import com.miledock.framework.common.enums.CommonStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.time.OffsetDateTime;

/** 应用登记及接入状态。 */
@Getter
@AllArgsConstructor
public class AppRespVO {

    @Schema(description = "应用主键")
    private final long id;

    @Schema(description = "应用编码")
    private final String appCode;

    @Schema(description = "应用名称")
    private final String name;

    @Schema(description = "应用说明")
    private final String description;

    @Schema(description = "应用状态")
    private final CommonStatusEnum status;

    @Schema(description = "是否内置应用")
    private final boolean builtin;

    @Schema(description = "是否已绑定服务端路由")
    private final boolean bound;

    @Schema(description = "应用会话版本")
    private final Long sessionVersion;

    @Schema(description = "创建时间")
    private final OffsetDateTime createTime;

    @Schema(description = "更新时间")
    private final OffsetDateTime updateTime;
}
