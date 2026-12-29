package com.miledock.module.system.controller.admin.permission.vo;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.Getter;import lombok.Setter;
import java.util.List;
/** 整体替换用户角色请求，空数组表示清空。 */
@Getter @Setter public class UserRoleAssignReqVO {
 @Schema(description="用户主键") @NotNull @Positive private Long userId;
 @Schema(description="角色主键集合，整体替换") @NotNull @Size(max=100) private List<@Positive Long> roleIds;
}
