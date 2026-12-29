package com.miledock.module.system.controller.admin.user.vo;

import com.miledock.framework.common.enums.CommonStatusEnum;
import com.miledock.framework.common.page.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** 系统用户分页查询对象。 */
@Getter
@Setter
public class UserPageReqVO extends PageParam {
    @Schema(description = "用户编码，模糊查询")
    @Size(max = 64)
    private String code;
    @Schema(description = "用户名称，模糊查询")
    @Size(max = 100)
    private String name;
    @Schema(description = "状态")
    private CommonStatusEnum status;
}
