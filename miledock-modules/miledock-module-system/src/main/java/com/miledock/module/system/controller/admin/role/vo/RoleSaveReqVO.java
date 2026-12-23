package com.miledock.module.system.controller.admin.role.vo;

import com.miledock.framework.common.enums.CommonStatusEnum;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** 保存角色。 */
@Schema(description = "保存角色")
public record RoleSaveReqVO(
        @Schema(description = "编号（更新必填）") @Positive Long id,
        @Schema(description = "角色名") @NotBlank @Size(max = 64) String name,
        @Schema(description = "角色编码") @NotBlank @Pattern(regexp = "[a-z][a-z0-9_]*") @Size(max = 64)
                String code,
        @Schema(description = "排序") @NotNull Integer sort,
        @Schema(description = "状态") @NotNull CommonStatusEnum status,
        @Schema(description = "备注") @Size(max = 500) String remark) {}
