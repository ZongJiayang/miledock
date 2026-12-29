package com.miledock.module.system.controller.admin.role.vo;
import com.miledock.framework.common.enums.CommonStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;import lombok.Getter;
import java.time.OffsetDateTime;
/** 角色详情。 */
@Getter @AllArgsConstructor public class RoleRespVO {
 @Schema(description="主键") private final Long id;
 @Schema(description="角色编码") private final String code;
 @Schema(description="角色名称") private final String name;
 @Schema(description="状态") private final CommonStatusEnum status;
 @Schema(description="备注") private final String remark;
 @Schema(description="创建时间") private final OffsetDateTime createTime;
 @Schema(description="更新时间") private final OffsetDateTime updateTime;
}
