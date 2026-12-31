package com.miledock.module.appbackend.service.data.endpoint;

import com.miledock.module.appbackend.enums.AggregateFunc;
import com.miledock.module.appbackend.enums.ComputeOp;
import com.miledock.module.appbackend.enums.EndpointOp;
import com.miledock.module.appbackend.enums.FilterOperator;
import com.miledock.module.appbackend.enums.SortRule;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** 已严格校验的接口执行计划，所有字段名、索引编码与操作符都来自服务端白名单配置。 */
public record EndpointPlan(
        EndpointOp op,
        InsertManyPlan insertMany,
        FindPlan find,
        AggregatePlan aggregate,
        List<String> updateAllowFields,
        boolean delete) {

    /** INSERT_MANY 执行计划。 */
    public record InsertManyPlan(String inputField, int maxRows, List<String> allowFields,
                                 Map<String, JsonNode> defaults, Map<String, Expr> computed) {}

    /** 受控计算表达式，只允许 ADD / SUB / MUL / DIV。 */
    public record Expr(ComputeOp op, List<Operand> operands) {}

    /** 表达式操作数：字段引用、数值常量或嵌套表达式。 */
    public record Operand(String field, BigDecimal constant, Expr nested) {
        public static Operand field(String name) {
            return new Operand(name, null, null);
        }

        public static Operand constant(BigDecimal value) {
            return new Operand(null, value, null);
        }

        public static Operand nested(Expr expr) {
            return new Operand(null, null, expr);
        }
    }

    /** FIND 执行计划。 */
    public record FindPlan(List<String> select, List<FilterDef> filters,
                           int defaultPageSize, int maxPageSize, SortRule sort) {}

    /** AGGREGATE 执行计划。 */
    public record AggregatePlan(List<FilterDef> filters, List<MetricDef> metrics) {}

    /** 过滤条件定义，param 为请求参数名，index 为已校验的索引编码。 */
    public record FilterDef(String param, String index, FilterOperator operator, boolean required) {}

    /** 统计指标定义。 */
    public record MetricDef(String alias, AggregateFunc func, String field) {}
}
