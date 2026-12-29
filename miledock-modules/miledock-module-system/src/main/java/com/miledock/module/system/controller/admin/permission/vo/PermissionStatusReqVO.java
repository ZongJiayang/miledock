package com.miledock.module.system.controller.admin.permission.vo;
import com.miledock.framework.common.enums.CommonStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.Getter;import lombok.Setter;
/** 变更权限状态请求。 */
@Getter @Setter public class PermissionStatusReqVO {
 @Schema(description="主键") @NotNull @Positive private Long id;
 @Schema(description="目标状态") @NotNull private CommonStatusEnum status;
}
