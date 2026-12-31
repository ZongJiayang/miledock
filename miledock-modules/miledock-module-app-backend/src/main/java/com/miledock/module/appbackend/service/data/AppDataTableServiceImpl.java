package com.miledock.module.appbackend.service.data;

import com.miledock.module.appbackend.controller.client.data.vo.AppDataTableImportReqVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataTableRespVO;
import com.miledock.module.appbackend.dal.dataobject.AppDataEndpointDO;
import com.miledock.module.appbackend.dal.dataobject.AppDataEndpointVersionDO;
import com.miledock.module.appbackend.dal.dataobject.AppDataTableDO;
import com.miledock.module.appbackend.dal.dataobject.DataRecordRow;
import com.miledock.module.appbackend.dal.mapper.AppDataEndpointMapper;
import com.miledock.module.appbackend.dal.mapper.AppDataIndexMapper;
import com.miledock.module.appbackend.dal.mapper.AppDataRecordMapper;
import com.miledock.module.appbackend.dal.mapper.AppDataTableMapper;
import com.miledock.module.appbackend.enums.AppDataErrors;
import com.miledock.module.appbackend.enums.DataEnv;
import com.miledock.module.appbackend.framework.AppDataAccess;
import com.miledock.module.appbackend.service.data.model.DataValidationException;
import com.miledock.module.appbackend.service.data.model.FieldDef;
import com.miledock.module.appbackend.service.data.model.IndexDef;
import com.miledock.module.appbackend.service.data.model.TableSchema;
import com.miledock.framework.common.exception.ErrorCode;
import com.miledock.framework.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** 虚拟表管理实现：导入校验、兼容变更检查、索引回填与 TEST 数据清理。 */
@Service
@RequiredArgsConstructor
public class AppDataTableServiceImpl implements AppDataTableService {
    /** 单应用最多 20 张虚拟表。 */
    private static final int MAX_TABLES_PER_APP = 20;
    /** 同步回填最大记录数，超过时拒绝并要求后续迁移任务处理。 */
    private static final int MAX_BACKFILL_RECORDS = 10_000;
    /** 回填时每批写入索引的记录数，避免单条 SQL 过大。 */
    private static final int BACKFILL_CHUNK = 200;

    private final AppDataAccess access;
    private final AppDataTableMapper tables;
    private final AppDataRecordMapper records;
    private final AppDataIndexMapper indexes;
    private final AppDataEndpointMapper endpoints;
    private final DataService data;
    private final JsonMapper json;

    @Override
    public List<AppDataTableRespVO> list(String centerCode) {
        long ownerId = access.ownerId();
        Long appId = tables.findApplicationId(ownerId, centerCode);
        if (appId == null) {
            return List.of();
        }
        List<AppDataTableRespVO> result = new ArrayList<>();
        for (AppDataTableDO table : tables.list(appId)) {
            result.add(toResp(appId, table));
        }
        return result;
    }

    @Override
    public AppDataTableRespVO get(String centerCode, String tableCode) {
        long ownerId = access.ownerId();
        Long appId = tables.findApplicationId(ownerId, centerCode);
        if (appId == null) {
            throw new ServiceException(AppDataErrors.APP_NOT_FOUND);
        }
        AppDataTableDO table = tables.findByCode(appId, tableCode);
        if (table == null) {
            throw new ServiceException(AppDataErrors.TABLE_NOT_FOUND);
        }
        return toResp(appId, table);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AppDataTableRespVO importSchema(AppDataTableImportReqVO request) {
        long ownerId = access.ownerId();
        String appName = AppDataAccess.normalizeAppName(
                request.appName() == null || request.appName().isBlank() ? request.centerCode() : request.appName());
        // 首次导入时登记应用，后续复用已有应用记录。
        Long appId = tables.ensureApplication(ownerId, request.centerCode(), UUID.randomUUID().toString(), appName);
        if (appId == null || tables.findApplicationId(ownerId, request.centerCode()) == null) {
            throw new ServiceException(AppDataErrors.APP_DISABLED);
        }
        TableSchema schema = TableSchema.parse(request.schema(), null);
        AppDataTableDO existing = tables.findByCode(appId, schema.tableCode());
        if (existing == null) {
            if (tables.countByApp(appId) >= MAX_TABLES_PER_APP) {
                throw new ServiceException(AppDataErrors.LIMIT_EXCEEDED);
            }
            tables.insert(appId, schema.tableCode(), schema.name(), schema.toJson().toString(),
                    schema.indexDefsJson().toString(), ownerId);
            return toResp(appId, tables.findByCode(appId, schema.tableCode()));
        }
        // 加行锁固定当前表定义，避免并发导入导致索引与 Schema 不一致。
        AppDataTableDO locked = tables.lock(appId, existing.getId());
        TableSchema oldSchema = TableSchema.parse(json.readTree(locked.getSchemaJson()), locked.getName());
        validateCompatibility(appId, locked, oldSchema, schema);
        boolean hasNewIndex = hasNewIndex(oldSchema, schema);
        if (hasNewIndex) {
            checkBackfillLimit(appId, locked.getId());
        }
        tables.updateSchema(appId, locked.getId(), schema.name(), schema.toJson().toString(),
                schema.indexDefsJson().toString(), ownerId);
        if (hasNewIndex) {
            // 与 Schema 更新处于同一事务，回填失败时整体回滚。
            rebuildIndexes(appId, locked.getId(), schema.toJson().toString(), ownerId);
        }
        return toResp(appId, tables.get(appId, locked.getId()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int clearTest(String centerCode, String tableCode) {
        long ownerId = access.ownerId();
        Long appId = tables.findApplicationId(ownerId, centerCode);
        if (appId == null) {
            throw new ServiceException(AppDataErrors.APP_NOT_FOUND);
        }
        AppDataTableDO table = requireEnabledTable(appId, tableCode);
        // 仅允许清理 TEST 环境，PROD 数据必须通过业务接口维护。
        return data.clearEnvironment(DataEnv.TEST, appId, table.getId(), ownerId);
    }

    @Override
    public AppDataTableDO requireEnabledTable(long appId, String tableCode) {
        AppDataTableDO table = tables.findByCode(appId, tableCode);
        if (table == null || table.getStatus() == null || table.getStatus() != 1) {
            throw new ServiceException(AppDataErrors.TABLE_NOT_FOUND);
        }
        return table;
    }

    /**
     * 校验 Schema 变更兼容性，遵循第一阶段保守策略：
     * 禁止删除字段、修改字段类型、修改或删除被已发布接口引用的索引；
     * 字段约束收紧时检查历史数据，确保已有记录仍满足新 Schema。
     */
    private void validateCompatibility(long appId, AppDataTableDO table, TableSchema oldSchema, TableSchema newSchema) {
        Set<String> removedOrChangedIndexes = new HashSet<>();
        for (IndexDef index : oldSchema.indexes()) {
            IndexDef next = newSchema.index(index.code());
            if (next == null || !next.field().equals(index.field()) || next.type() != index.type()) {
                removedOrChangedIndexes.add(index.code());
            }
        }
        if (!removedOrChangedIndexes.isEmpty()) {
            requireNotReferencedByPublishedEndpoints(appId, table.getId(), removedOrChangedIndexes);
        }
        for (FieldDef oldField : oldSchema.fields()) {
            FieldDef newField = newSchema.field(oldField.name());
            if (newField == null) {
                throw conflict("不允许删除已有字段：" + oldField.name());
            }
            if (newField.type() != oldField.type()) {
                throw conflict("字段类型不允许修改：" + oldField.name());
            }
        }
        // 历史记录必须同时满足新 Schema 的必填、范围和枚举约束，否则拒绝变更。
        validateExistingRecords(appId, table.getId(), newSchema);
    }

    private void requireNotReferencedByPublishedEndpoints(long appId, long tableId, Set<String> indexCodes) {
        for (AppDataEndpointDO endpoint : endpoints.list(appId)) {
            if (!Long.valueOf(tableId).equals(endpoint.getTableId()) || endpoint.getPublishedVersion() == null) {
                continue;
            }
            AppDataEndpointVersionDO version = endpoints.findVersion(endpoint.getId(), endpoint.getPublishedVersion());
            if (version == null) {
                continue;
            }
            JsonNode snapshot = json.readTree(version.getConfigJson());
            JsonNode filters = snapshot.path("config").path("filters");
            if (!filters.isArray()) {
                continue;
            }
            for (JsonNode filter : filters) {
                JsonNode indexNode = filter.get("index");
                if (indexNode != null && indexNode.isString() && indexCodes.contains(indexNode.stringValue())) {
                    throw conflict("索引被已发布接口引用，无法删除或变更：" + indexNode.stringValue());
                }
            }
        }
    }

    private void validateExistingRecords(long appId, long tableId, TableSchema newSchema) {
        for (DataEnv env : DataEnv.values()) {
            for (DataRecordRow row : records.listForBackfill(appId, tableId, env.name(), Integer.MAX_VALUE)) {
                try {
                    newSchema.validateRecord(json.readTree(row.getData()), "record[" + row.getId() + "]");
                } catch (DataValidationException ex) {
                    throw conflict("历史数据与新 Schema 不兼容：" + ex.detail());
                }
            }
        }
    }

    private boolean hasNewIndex(TableSchema oldSchema, TableSchema newSchema) {
        for (IndexDef index : newSchema.indexes()) {
            IndexDef old = oldSchema.index(index.code());
            if (old == null || !old.field().equals(index.field()) || old.type() != index.type()) {
                return true;
            }
        }
        return false;
    }

    private void checkBackfillLimit(long appId, long tableId) {
        long total = 0;
        for (DataEnv env : DataEnv.values()) {
            total += records.count(appId, tableId, env.name(), List.of());
        }
        if (total > MAX_BACKFILL_RECORDS) {
            throw new ServiceException(new ErrorCode(AppDataErrors.LIMIT_EXCEEDED.code(),
                    "记录数超过 10000，暂不支持同步回填索引"));
        }
    }

    /** 清理该表全部索引后按新定义重建，保证回填不触发唯一键冲突。 */
    private void rebuildIndexes(long appId, long tableId, String schemaJson, long operator) {
        for (DataEnv env : DataEnv.values()) {
            indexes.deleteByTableEnv(tableId, env.name());
            List<DataRecordRow> rows = records.listForBackfill(appId, tableId, env.name(), Integer.MAX_VALUE);
            for (int i = 0; i < rows.size(); i += BACKFILL_CHUNK) {
                List<DataRecordRow> chunk = rows.subList(i, Math.min(i + BACKFILL_CHUNK, rows.size()));
                data.insertIndexes(tableId, env, schemaJson, chunk, operator);
            }
        }
    }

    private AppDataTableRespVO toResp(long appId, AppDataTableDO table) {
        JsonNode schema = json.readTree(table.getSchemaJson());
        List<AppDataTableRespVO.IndexItem> indexItems = new ArrayList<>();
        if (table.getIndexDefs() != null && !table.getIndexDefs().isBlank()) {
            JsonNode defs = json.readTree(table.getIndexDefs());
            if (defs != null && defs.isArray()) {
                for (JsonNode def : defs) {
                    indexItems.add(new AppDataTableRespVO.IndexItem(
                            def.path("code").asString(), def.path("field").asString(), def.path("type").asString()));
                }
            }
        }
        long testCount = records.count(appId, table.getId(), DataEnv.TEST.name(), List.of());
        long prodCount = records.count(appId, table.getId(), DataEnv.PROD.name(), List.of());
        return new AppDataTableRespVO(table.getTableCode(), table.getName(),
                table.getSchemaVersion() == null ? 0 : table.getSchemaVersion(),
                table.getStatus() == null ? 0 : table.getStatus(),
                schema, indexItems, testCount, prodCount, table.getUpdateTime());
    }

    private ServiceException conflict(String message) {
        return new ServiceException(new ErrorCode(AppDataErrors.SCHEMA_VERSION_CONFLICT.code(), message));
    }
}
