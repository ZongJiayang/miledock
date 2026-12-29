package com.miledock.module.system.controller.admin.role.vo;

import com.miledock.framework.common.enums.CommonStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;

/** 变更角色状态请求。 */
@Getter
@Setter
public class RoleStatusReqVO {
    @Schema(description = "角色主键")
    @NotNull @Positive
    private Long id;
    @Schema(description = "目标状态")
    @NotNull
    private CommonStatusEnum status;
}
