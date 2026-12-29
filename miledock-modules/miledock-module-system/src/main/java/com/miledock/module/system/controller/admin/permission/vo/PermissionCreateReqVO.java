package com.miledock.module.system.controller.admin.permission.vo;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;import jakarta.validation.constraints.Size;
import lombok.Getter;import lombok.Setter;
/** 新增权限请求。编码须符合模块:资源:操作字面格式且拒绝通配符。 */
@Getter @Setter public class PermissionCreateReqVO {
 @Schema(description="权限编码，例如 system:user:query") @NotBlank @Size(max=128) private String code;
 @Schema(description="权限名称") @NotBlank @Size(max=100) private String name;
 @Schema(description="备注") @Size(max=500) private String remark;
}
