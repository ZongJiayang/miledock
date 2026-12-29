package com.miledock.module.system.controller.admin.role.vo;
import com.miledock.framework.common.enums.CommonStatusEnum;
import com.miledock.framework.common.page.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Getter;import lombok.Setter;
/** 角色分页查询对象。 */
@Getter @Setter public class RolePageReqVO extends PageParam {
 @Schema(description="角色编码，模糊查询") @Size(max=64) private String code;
 @Schema(description="角色名称，模糊查询") @Size(max=100) private String name;
 @Schema(description="状态") private CommonStatusEnum status;
}
