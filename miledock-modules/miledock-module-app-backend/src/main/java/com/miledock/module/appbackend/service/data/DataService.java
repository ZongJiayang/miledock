package com.miledock.module.appbackend.service.data;

import com.miledock.module.appbackend.dal.dataobject.DataRecordRow;
import com.miledock.module.appbackend.enums.DataEnv;
import com.miledock.module.appbackend.framework.DataContext;
import com.miledock.module.appbackend.service.data.model.AggregateCommand;
import com.miledock.module.appbackend.service.data.model.DeleteCommand;
import com.miledock.module.appbackend.service.data.model.InsertResult;
import com.miledock.module.appbackend.service.data.model.PageResult;
import com.miledock.module.appbackend.service.data.model.QueryCondition;
import com.miledock.module.appbackend.service.data.model.UpdateCommand;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;

/**
 * 统一数据访问服务边界，声明式接口与未来云函数都通过它读写业务数据。
 * 内部负责业务数据与类型化索引的一致性，不依赖 HTTP、iframe 或接口配置。
 */
public interface DataService {
    /** 批量新增已校验的记录，整批事务提交，返回字符串形式的记录 ID。 */
    InsertResult insert(DataContext context, String tableCode, List<JsonNode> records);

    /** 按受控条件分页查询，返回按 select 裁剪且带字符串 ID 的记录。 */
    PageResult find(DataContext context, String tableCode, QueryCondition condition, List<String> select);

    /** 更新白名单字段，返回实际更新条数并同步重建受影响索引。 */
    int update(DataContext context, String tableCode, UpdateCommand command, List<String> allowFields);

    /** 逻辑删除业务记录并同步清理索引，返回实际删除条数。 */
    int delete(DataContext context, String tableCode, DeleteCommand command);

    /** 在数据库侧执行白名单聚合统计。 */
    Map<String, JsonNode> aggregate(DataContext context, String tableCode, AggregateCommand command);

    /** 将现有有效记录按指定 Schema 的索引定义回填为类型化索引，在调用方事务内执行。 */
    void insertIndexes(long tableId, DataEnv env, String schemaJson, List<DataRecordRow> records, long operator);

    /** 逻辑删除指定表在某环境下的全部记录和索引，返回清理的记录数。 */
    int clearEnvironment(DataEnv env, long appId, long tableId, long operator);

    /** 统计指定表在某环境下的有效记录数。 */
    long count(DataEnv env, long appId, long tableId);

    /** 判断指定表在某环境下的记录数是否超过阈值。 */
    boolean exceeds(DataEnv env, long appId, long tableId, long limit);

    /** 查询指定表某环境下的有效记录，供索引回填使用。 */
    List<DataRecordRow> listForBackfill(DataEnv env, long appId, long tableId, int limit);
}
