package com.miledock.module.appbackend.service.data.model;

import com.miledock.module.appbackend.enums.FilterOperator;

import java.util.List;

/** 数据查询的受控过滤条件，由服务端按发布配置或查询参数构建，多个条件之间为 AND。 */
public record QueryCondition(
        List<FilterSpec> filters,
        int page,
        int pageSize,
        String sort) {

    /** 单个索引过滤条件，值为类型化索引值，indexCode 必须来自已校验 Schema。 */
    public record FilterSpec(String indexCode, FilterOperator operator, FieldDef.TypedValue value) {
        public static FilterSpec of(String indexCode, FilterOperator operator, FieldDef.TypedValue value) {
            return new FilterSpec(indexCode, operator, value);
        }
    }
}
