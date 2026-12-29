package com.miledock.module.system.controller.admin.menu.vo;

import com.miledock.framework.common.enums.CommonStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;

/** 变更菜单状态请求。停用父级会使整个子树的用户端菜单失效。 */
@Getter
@Setter
public class MenuStatusReqVO {
    @Schema(description = "菜单主键")
    @NotNull
    @Positive
    private Long id;
    @Schema(description = "目标状态")
    @NotNull
    private CommonStatusEnum status;
}
