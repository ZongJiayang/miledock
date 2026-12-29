package com.miledock.module.system.controller.admin.permission.vo;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.Getter;import lombok.Setter;
import java.util.List;
/** 整体替换角色权限请求，空数组表示清空。内置超级管理员角色禁止改写。 */
@Getter @Setter public class RolePermissionAssignReqVO {
 @Schema(description="角色主键") @NotNull @Positive private Long roleId;
 @Schema(description="权限主键集合，整体替换") @NotNull @Size(max=500) private List<@Positive Long> permissionIds;
}
