package com.miledock.module.system.controller.admin.permission.vo;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.Getter;import lombok.Setter;
/** 编辑权限请求。 */
@Getter @Setter public class PermissionUpdateReqVO {
 @Schema(description="主键") @NotNull @Positive private Long id;
 @Schema(description="权限编码") @NotBlank @Size(max=128) private String code;
 @Schema(description="权限名称") @NotBlank @Size(max=100) private String name;
 @Schema(description="备注，传空可清除") @Size(max=500) private String remark;
}
