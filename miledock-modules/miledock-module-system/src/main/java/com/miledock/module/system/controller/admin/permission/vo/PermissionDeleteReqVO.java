package com.miledock.module.system.controller.admin.permission.vo;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.Getter;import lombok.Setter;
/** 删除权限请求。逻辑删除并清理角色绑定。 */
@Getter @Setter public class PermissionDeleteReqVO {
 @Schema(description="主键") @NotNull @Positive private Long id;
}
