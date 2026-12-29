package com.miledock.module.system.controller.admin.permission.vo;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;import lombok.Getter;
import java.util.List;
/** 用户有效角色与权限。 */
@Getter @AllArgsConstructor public class UserPermissionRespVO {
 @Schema(description="用户主键") private final Long userId;
 @Schema(description="有效角色编码集合") private final List<String> roleCodes;
 @Schema(description="有效权限编码集合") private final List<String> permissionCodes;
}
