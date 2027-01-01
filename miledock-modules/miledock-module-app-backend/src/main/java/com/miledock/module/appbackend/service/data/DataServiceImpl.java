package com.miledock.module.appbackend.service.data;

import com.miledock.module.appbackend.dal.dataobject.AppDataIndexDO;
import com.miledock.module.appbackend.dal.dataobject.AppDataTableDO;
import com.miledock.module.appbackend.dal.dataobject.DataRecordRow;
import com.miledock.module.appbackend.dal.mapper.AppDataIndexMapper;
import com.miledock.module.appbackend.dal.mapper.AppDataRecordMapper;
import com.miledock.module.appbackend.dal.mapper.AppDataTableMapper;
import com.miledock.module.appbackend.enums.AggregateFunc;
import com.miledock.module.appbackend.enums.AppDataErrors;
import com.miledock.module.appbackend.enums.DataEnv;
import com.miledock.module.appbackend.framework.DataContext;
import com.miledock.module.appbackend.service.data.model.AggregateCommand;
import com.miledock.module.appbackend.service.data.model.DataValidationException;
import com.miledock.module.appbackend.service.data.model.DeleteCommand;
import com.miledock.module.appbackend.service.data.model.FieldDef;
import com.miledock.module.appbackend.service.data.model.IndexDef;
import com.miledock.module.appbackend.service.data.model.InsertResult;
import com.miledock.module.appbackend.service.data.model.PageResult;
import com.miledock.module.appbackend.service.data.model.QueryCondition;
import com.miledock.module.appbackend.service.data.model.SqlFilter;
import com.miledock.module.appbackend.service.data.model.TableSchema;
import com.miledock.module.appbackend.service.data.model.UpdateCommand;
import com.miledock.framework.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 统一数据访问实现：维护业务记录与类型化索引的事务一致性，并执行受控查询与聚合。 */
@Service
@RequiredArgsConstructor
public class DataServiceImpl implements DataService {
    private static final JsonNodeFactory NODES = JsonNodeFactory.instance;
    /** 单条业务 JSON 最大 16 KiB。 */
    private static final int MAX_RECORD_BYTES = 16 * 1024;
    /** 单次批量操作最多 50 条。 */
    private static final int MAX_BATCH_ROWS = 50;
    /** 聚合结果与求和的数值安全上限，避免 numeric 溢出。 */
    private static final BigDecimal AGGREGATE_LIMIT = new BigDecimal("1E30");

    private final AppDataTableMapper tables;
    private final AppDataRecordMapper records;
    private final AppDataIndexMapper indexes;
    private final JsonMapper json;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public InsertResult insert(DataContext context, String tableCode, List<JsonNode> recordJsons) {
        if (recordJsons == null || recordJsons.isEmpty() || recordJsons.size() > MAX_BATCH_ROWS) {
            throw new ServiceException(AppDataErrors.LIMIT_EXCEEDED);
        }
        AppDataTableDO table = requireEnabledTable(context, tableCode);
        TableSchema schema = parseSchema(table);
        List<Long> inserted = new ArrayList<>();
        for (JsonNode data : recordJsons) {
            if (data.toString().getBytes(StandardCharsets.UTF_8).length > MAX_RECORD_BYTES) {
                throw new ServiceException(AppDataErrors.LIMIT_EXCEEDED);
            }
            long id = records.insert(context.appId(), table.getId(), context.env().name(),
                    data.toString(), context.ownerId());
            inserted.add(id);
            writeIndexes(table.getId(), schema, context.env(), id, data, context.ownerId());
        }
        List<String> ids = inserted.stream().map(String::valueOf).toList();
        return new InsertResult(inserted.size(), ids);
    }

    @Override
    public PageResult find(DataContext context, String tableCode, QueryCondition condition, List<String> select) {
        if (condition.page() < 1 || condition.pageSize() < 1 || condition.pageSize() > 100) {
            throw new ServiceException(AppDataErrors.VALIDATION_ERROR);
        }
        AppDataTableDO table = requireEnabledTable(context, tableCode);
        TableSchema schema = parseSchema(table);
        List<SqlFilter> filters = toSqlFilters(schema, condition.filters());
        boolean sortIdAsc = "ID_ASC".equals(condition.sort());
        long total = records.count(context.appId(), table.getId(), context.env().name(), filters);
        // 页码偏移量按最大页码与页大小计算，防止越界。
        long offset = (long) (condition.page() - 1) * condition.pageSize();
        List<DataRecordRow> rows = records.findPage(context.appId(), table.getId(), context.env().name(),
                filters, offset, condition.pageSize(), sortIdAsc);
        ArrayNode list = NODES.arrayNode();
        for (DataRecordRow row : rows) {
            list.add(project(row, select));
        }
        return new PageResult(list, total, condition.page(), condition.pageSize());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int update(DataContext context, String tableCode, UpdateCommand command, List<String> allowFields) {
        if (command.ids() == null || command.ids().isEmpty() || command.ids().size() > MAX_BATCH_ROWS) {
            throw new ServiceException(AppDataErrors.LIMIT_EXCEEDED);
        }
        AppDataTableDO table = requireEnabledTable(context, tableCode);
        TableSchema schema = parseSchema(table);
        if (command.patch().isEmpty()) {
            throw new ServiceException(AppDataErrors.VALIDATION_ERROR);
        }
        Map<String, Object> validatedPatch = new LinkedHashMap<>();
        for (Map.Entry<String, JsonNode> entry : command.patch().entrySet()) {
            if (!allowFields.contains(entry.getKey())) {
                throw DataValidationException.field(entry.getKey(), "不在允许更新的字段中");
            }
            FieldDef field = schema.field(entry.getKey());
            if (field == null) {
                throw DataValidationException.field(entry.getKey(), "不是已定义的字段");
            }
            if (entry.getValue() == null || entry.getValue().isNull()) {
                if (field.required()) {
                    throw DataValidationException.field(entry.getKey(), "不能为空");
                }
                validatedPatch.put(entry.getKey(), null);
            } else {
                validatedPatch.put(entry.getKey(), field.toValue(entry.getValue(), entry.getKey()));
            }
        }
        // 锁行保证并发更新串行执行，后续索引重建与记录内容保持一致。
        List<DataRecordRow> locked = records.lockByIds(context.appId(), table.getId(), context.env().name(),
                command.ids());
        // ids 必须是列表返回的记录主键 id；任一不存在（或已删除）整体拒绝，避免部分更新。
        if (locked.size() != command.ids().size()) {
            throw new ServiceException(AppDataErrors.RECORD_NOT_FOUND);
        }
        int updated = 0;
        for (DataRecordRow row : locked) {
            ObjectNode merged = parseData(row.getData());
            for (Map.Entry<String, Object> entry : validatedPatch.entrySet()) {
                if (entry.getValue() == null) {
                    merged.remove(entry.getKey());
                } else {
                    merged.set(entry.getKey(), schema.field(entry.getKey()).toJson(entry.getValue()));
                }
            }
            if (merged.toString().getBytes(StandardCharsets.UTF_8).length > MAX_RECORD_BYTES) {
                throw new ServiceException(AppDataErrors.LIMIT_EXCEEDED);
            }
            records.updateData(context.appId(), table.getId(), context.env().name(), row.getId(),
                    merged.toString(), context.ownerId());
            // 先清理该记录旧索引，再按合并后的正文重建，保证索引与数据一致。
            indexes.deleteByRecordIds(List.of(row.getId()));
            writeIndexes(table.getId(), schema, context.env(), row.getId(), merged, context.ownerId());
            updated++;
        }
        return updated;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int delete(DataContext context, String tableCode, DeleteCommand command) {
        if (command.ids() == null || command.ids().isEmpty() || command.ids().size() > MAX_BATCH_ROWS) {
            throw new ServiceException(AppDataErrors.LIMIT_EXCEEDED);
        }
        AppDataTableDO table = requireEnabledTable(context, tableCode);
        List<DataRecordRow> locked = records.lockByIds(context.appId(), table.getId(), context.env().name(),
                command.ids());
        // 与更新一致：ids 必须是列表返回的记录主键 id，任一不存在整体拒绝，避免误删子集。
        if (locked.size() != command.ids().size()) {
            throw new ServiceException(AppDataErrors.RECORD_NOT_FOUND);
        }
        List<Long> ids = locked.stream().map(DataRecordRow::getId).toList();
        int deleted = records.softDelete(context.appId(), table.getId(), context.env().name(), ids,
                context.ownerId());
        indexes.deleteByRecordIds(ids);
        return deleted;
    }

    @Override
    public Map<String, JsonNode> aggregate(DataContext context, String tableCode, AggregateCommand command) {
        AppDataTableDO table = requireEnabledTable(context, tableCode);
        TableSchema schema = parseSchema(table);
        List<SqlFilter> filters = toSqlFilters(schema, command.filters());
        Map<String, JsonNode> result = new LinkedHashMap<>();
        for (AggregateCommand.Metric metric : command.metrics()) {
            AggregateFunc func = metric.func();
            // 聚合在数据库侧完成，不在内存中先分页再汇总。
            if (func == AggregateFunc.COUNT) {
                result.put(metric.alias(), NODES.numberNode(records.aggregateCount(context.appId(), table.getId(),
                        context.env().name(), filters)));
                continue;
            }
            FieldDef field = schema.field(metric.field());
            if (field == null || !field.type().numeric()) {
                throw new ServiceException(AppDataErrors.VALIDATION_ERROR);
            }
            BigDecimal value = switch (func) {
                case SUM -> records.aggregateSum(context.appId(), table.getId(), context.env().name(), filters,
                        metric.field());
                case MIN -> records.aggregateMin(context.appId(), table.getId(), context.env().name(), filters,
                        metric.field());
                case MAX -> records.aggregateMax(context.appId(), table.getId(), context.env().name(), filters,
                        metric.field());
                default -> throw new ServiceException(AppDataErrors.VALIDATION_ERROR);
            };
            result.put(metric.alias(), boundedNumber(value));
        }
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void insertIndexes(long tableId, DataEnv env, String schemaJson, List<DataRecordRow> recordsToIndex,
                              long operator) {
        if (recordsToIndex == null || recordsToIndex.isEmpty()) {
            return;
        }
        TableSchema schema = TableSchema.parse(json.readTree(schemaJson), null);
        if (schema.indexes().isEmpty()) {
            return;
        }
        for (DataRecordRow record : recordsToIndex) {
            writeIndexes(tableId, schema, env, record.getId(), parseData(record.getData()), operator);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int clearEnvironment(DataEnv env, long appId, long tableId, long operator) {
        int cleared = records.softDeleteAll(appId, tableId, env.name());
        indexes.deleteByTableEnv(tableId, env.name());
        return cleared;
    }

    @Override
    public long count(DataEnv env, long appId, long tableId) {
        return records.count(appId, tableId, env.name(), List.of());
    }

    @Override
    public boolean exceeds(DataEnv env, long appId, long tableId, long limit) {
        return records.count(appId, tableId, env.name(), List.of()) > limit;
    }

    @Override
    public List<DataRecordRow> listForBackfill(DataEnv env, long appId, long tableId, int limit) {
        return records.listForBackfill(appId, tableId, env.name(), limit);
    }

    /** 读取上下文内的启用虚拟表，不存在或停用时拒绝。 */
    private AppDataTableDO requireEnabledTable(DataContext context, String tableCode) {
        AppDataTableDO table = tables.findByCode(context.appId(), tableCode);
        if (table == null || table.getStatus() == null || table.getStatus() != 1) {
            throw new ServiceException(AppDataErrors.TABLE_NOT_FOUND);
        }
        return table;
    }

    private TableSchema parseSchema(AppDataTableDO table) {
        return TableSchema.parse(json.readTree(table.getSchemaJson()), table.getName());
    }

    private ObjectNode parseData(String data) {
        JsonNode node = json.readTree(data);
        return node != null && node.isObject() ? (ObjectNode) node : NODES.objectNode();
    }

    /** 按 select 白名单裁剪记录，返回字符串形式记录 ID。 */
    private ObjectNode project(DataRecordRow row, List<String> select) {
        ObjectNode source = parseData(row.getData());
        ObjectNode target = NODES.objectNode();
        target.put("id", String.valueOf(row.getId()));
        for (String field : select) {
            JsonNode value = source.get(field);
            if (value != null && !value.isNull()) {
                target.set(field, value);
            }
        }
        return target;
    }

    /** 按索引定义提取记录的类型化索引值，同一索引行只写入对应类型的值列。 */
    private void writeIndexes(long tableId, TableSchema schema, DataEnv env, long recordId,
                              JsonNode data, long operator) {
        if (schema.indexes().isEmpty()) {
            return;
        }
        List<AppDataIndexDO> rows = new ArrayList<>();
        for (IndexDef index : schema.indexes()) {
            JsonNode raw = data.get(index.field());
            if (raw == null || raw.isNull()) {
                continue;
            }
            FieldDef field = schema.field(index.field());
            if (field == null) {
                continue;
            }
            Object internal = field.toValue(raw, index.field());
            FieldDef.TypedValue typed = FieldDef.indexValue(index.type(), internal);
            if (typed != null) {
                rows.add(indexRow(tableId, recordId, env, index, typed));
            }
        }
        if (!rows.isEmpty()) {
            indexes.insertBatch(rows, operator);
        }
    }

    private AppDataIndexDO indexRow(long tableId, long recordId, DataEnv env, IndexDef index,
                                    FieldDef.TypedValue typed) {
        AppDataIndexDO row = new AppDataIndexDO();
        row.setTableId(tableId);
        row.setRecordId(recordId);
        row.setEnv(env.name());
        row.setIndexCode(index.code());
        row.setValueType(typed.type().name());
        row.setTextVal(typed.textVal());
        row.setNumVal(typed.numVal());
        row.setBoolVal(typed.boolVal());
        row.setTimeVal(typed.timeVal());
        return row;
    }

    /** 将已由配置解析器构建的过滤条件映射到当前 Schema 的索引定义，任何非法引用都拒绝。 */
    private List<SqlFilter> toSqlFilters(TableSchema schema, List<QueryCondition.FilterSpec> specs) {
        if (specs == null || specs.isEmpty()) {
            return List.of();
        }
        List<SqlFilter> filters = new ArrayList<>();
        for (QueryCondition.FilterSpec spec : specs) {
            IndexDef index = schema.index(spec.indexCode());
            if (index == null || spec.value() == null || index.type() != spec.value().type()) {
                throw new ServiceException(AppDataErrors.VALIDATION_ERROR);
            }
            if (!spec.operator().supports(index.type())) {
                throw new ServiceException(AppDataErrors.VALIDATION_ERROR);
            }
            filters.add(SqlFilter.of(index.code(), index.type().name(), spec.operator(), spec.value()));
        }
        return filters;
    }

    private JsonNode boundedNumber(BigDecimal value) {
        if (value == null) {
            return NODES.nullNode();
        }
        if (value.abs().compareTo(AGGREGATE_LIMIT) > 0) {
            throw new ServiceException(AppDataErrors.LIMIT_EXCEEDED);
        }
        return NODES.numberNode(value);
    }
}
