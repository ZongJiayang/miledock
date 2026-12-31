package com.miledock.module.appbackend.service.data.model;

import com.miledock.module.appbackend.enums.AggregateFunc;

import java.util.List;

/** 聚合统计命令，指标与过滤均来自已校验配置。 */
public record AggregateCommand(List<QueryCondition.FilterSpec> filters, List<Metric> metrics) {
    /** 单个统计指标，alias 为返回字段名。 */
    public record Metric(String alias, AggregateFunc func, String field) {}
}
