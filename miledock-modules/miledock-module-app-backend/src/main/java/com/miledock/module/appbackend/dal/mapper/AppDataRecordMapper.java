package com.miledock.module.appbackend.dal.mapper;

import com.miledock.module.appbackend.dal.dataobject.DataRecordRow;
import com.miledock.module.appbackend.service.data.model.SqlFilter;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.math.BigDecimal;
import java.util.List;

/** 业务数据记录数据访问，所有读写同时限定 app_id、table_id、env 与未删除状态。 */
@Mapper
public interface AppDataRecordMapper {
    /** 新增单条记录并返回主键。 */
    Long insert(@Param("appId") long appId, @Param("tableId") long tableId, @Param("env") String env,
                @Param("data") String data, @Param("operator") long operator);

    /** 统计指定上下文下的有效记录数，filters 为空表示不过滤。 */
    long count(@Param("appId") long appId, @Param("tableId") long tableId, @Param("env") String env,
               @Param("filters") List<SqlFilter> filters);

    /** 分页查询记录，filters 为空表示不过滤，排序由 SortRule 白名单决定。 */
    List<DataRecordRow> findPage(@Param("appId") long appId, @Param("tableId") long tableId,
                                 @Param("env") String env, @Param("filters") List<SqlFilter> filters,
                                 @Param("offset") long offset, @Param("limit") int limit,
                                 @Param("sortIdAsc") boolean sortIdAsc);

    /** 按 ID 列表加锁加载属于当前上下文的记录，用于更新与删除。 */
    List<DataRecordRow> lockByIds(@Param("appId") long appId, @Param("tableId") long tableId,
                                  @Param("env") String env, @Param("ids") List<Long> ids);

    /** 覆盖指定记录的业务数据正文与修改人，正文已由服务端完成合并与校验。 */
    int updateData(@Param("appId") long appId, @Param("tableId") long tableId, @Param("env") String env,
                   @Param("id") long id, @Param("data") String data, @Param("operator") long operator);

    /** 逻辑删除指定记录。 */
    int softDelete(@Param("appId") long appId, @Param("tableId") long tableId, @Param("env") String env,
                   @Param("ids") List<Long> ids, @Param("operator") long operator);

    /** 逻辑删除指定表在环境下的全部记录并返回清理数量。 */
    int softDeleteAll(@Param("appId") long appId, @Param("tableId") long tableId, @Param("env") String env);

    /** 聚合计数，filters 为空表示不过滤。 */
    long aggregateCount(@Param("appId") long appId, @Param("tableId") long tableId, @Param("env") String env,
                        @Param("filters") List<SqlFilter> filters);

    /** 聚合求和，field 已由 Schema 校验为数值字段。 */
    BigDecimal aggregateSum(@Param("appId") long appId, @Param("tableId") long tableId, @Param("env") String env,
                            @Param("filters") List<SqlFilter> filters, @Param("field") String field);

    /** 聚合最小值。 */
    BigDecimal aggregateMin(@Param("appId") long appId, @Param("tableId") long tableId, @Param("env") String env,
                            @Param("filters") List<SqlFilter> filters, @Param("field") String field);

    /** 聚合最大值。 */
    BigDecimal aggregateMax(@Param("appId") long appId, @Param("tableId") long tableId, @Param("env") String env,
                            @Param("filters") List<SqlFilter> filters, @Param("field") String field);

    /** 查询表在某环境下的有效记录，用于索引回填。 */
    List<DataRecordRow> listForBackfill(@Param("appId") long appId, @Param("tableId") long tableId,
                                        @Param("env") String env, @Param("limit") int limit);
}
