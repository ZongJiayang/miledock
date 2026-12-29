package com.miledock.module.system.controller.admin.user.vo;

import com.miledock.framework.common.enums.CommonStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;

/** 变更用户状态请求。 */
@Getter
@Setter
public class UserStatusReqVO {
    @Schema(description = "用户主键")
    @NotNull @Positive
    private Long id;
    @Schema(description = "目标状态")
    @NotNull
    private CommonStatusEnum status;
}
