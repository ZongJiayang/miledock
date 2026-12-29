package com.miledock.module.system.controller.admin.user.vo;

import com.miledock.framework.common.enums.CommonStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.time.OffsetDateTime;

/** 系统用户详情。 */
@Getter
@AllArgsConstructor
public class UserRespVO {
    @Schema(description = "用户主键")
    private final Long id;
    @Schema(description = "统一账号ID")
    private final Long accountId;
    @Schema(description = "用户编码")
    private final String code;
    @Schema(description = "用户名称")
    private final String name;
    @Schema(description = "头像地址")
    private final String avatar;
    @Schema(description = "状态")
    private final CommonStatusEnum status;
    @Schema(description = "备注")
    private final String remark;
    @Schema(description = "创建时间")
    private final OffsetDateTime createTime;
    @Schema(description = "更新时间")
    private final OffsetDateTime updateTime;
}
