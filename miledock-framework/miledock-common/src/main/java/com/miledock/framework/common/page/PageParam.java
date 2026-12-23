package com.miledock.framework.common.page;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import lombok.Getter;
import lombok.Setter;

/** 分页参数，页码从一开始。 */
@Getter
@Setter
public class PageParam {
    @Min(1)
    @Max(1000000)
    @Schema(description = "页码，从一开始", defaultValue = "1")
    private long pageNo = 1;

    @Min(1)
    @Max(100)
    @Schema(description = "每页条数，上限一百", defaultValue = "20")
    private long pageSize = 20;
}
