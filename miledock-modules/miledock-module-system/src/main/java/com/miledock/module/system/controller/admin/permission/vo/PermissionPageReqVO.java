package com.miledock.module.system.controller.admin.permission.vo;
import com.miledock.framework.common.enums.CommonStatusEnum;
import com.miledock.framework.common.page.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Getter;import lombok.Setter;
/** 权限分页查询对象。 */
@Getter @Setter public class PermissionPageReqVO extends PageParam {
 @Schema(description="权限编码，模糊查询") @Size(max=128) private String code;
 @Schema(description="权限名称，模糊查询") @Size(max=100) private String name;
 @Schema(description="状态") private CommonStatusEnum status;
}
