package com.miledock.module.user.controller.admin.user.vo;

import com.miledock.framework.common.enums.CommonStatusEnum;
import com.miledock.framework.common.page.PageParam;

import io.swagger.v3.oas.annotations.media.Schema;

import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

/** 用户分页条件。 */
@Getter
@Setter
public class UserPageReqVO extends PageParam {
    @Schema(description = "用户名")
    private String username;

    @Schema(description = "昵称")
    private String nickname;

    @Schema(description = "状态")
    private CommonStatusEnum status;

    @Schema(description = "创建时间起（含）")
    private OffsetDateTime start;

    @Schema(description = "创建时间止（不含）")
    private OffsetDateTime end;
}
