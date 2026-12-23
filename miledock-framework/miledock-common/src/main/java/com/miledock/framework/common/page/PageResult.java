package com.miledock.framework.common.page;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** 分页结果。 */
public record PageResult<T>(
        @Schema(description = "本页记录") List<T> list, @Schema(description = "匹配的记录总数") long total) {}
