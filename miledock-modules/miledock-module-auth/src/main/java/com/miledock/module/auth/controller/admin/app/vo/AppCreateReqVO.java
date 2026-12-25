package com.miledock.module.auth.controller.admin.app.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 登记应用请求。 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class AppCreateReqVO {

    @Schema(description = "应用编码，创建后固定")
    @NotBlank
    @Pattern(regexp = "[a-z][a-z0-9-]{0,63}")
    private String appCode;

    @Schema(description = "应用名称")
    @NotBlank
    @Size(max = 128)
    private String name;

    @Schema(description = "应用说明")
    @Size(max = 500)
    private String description;
}
