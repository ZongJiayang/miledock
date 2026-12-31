package com.miledock.module.appbackend.service.data;

import com.miledock.module.appbackend.controller.client.data.vo.AppDataRecordAffectRespVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataRecordCreateReqVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataRecordCreateRespVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataRecordDeleteReqVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataRecordPreviewRespVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataRecordUpdateReqVO;
import com.miledock.module.appbackend.dal.dataobject.AppDataTableDO;
import com.miledock.module.appbackend.dal.dataobject.DataRecordRow;
import com.miledock.module.appbackend.dal.mapper.AppDataRecordMapper;
import com.miledock.module.appbackend.dal.mapper.AppDataTableMapper;
import com.miledock.module.appbackend.enums.AppDataErrors;
import com.miledock.module.appbackend.enums.DataEnv;
import com.miledock.module.appbackend.framework.AppDataAccess;
import com.miledock.module.appbackend.framework.DataContext;
import com.miledock.module.appbackend.service.data.model.DataValidationException;
import com.miledock.module.appbackend.service.data.model.DeleteCommand;
import com.miledock.module.appbackend.service.data.model.FieldDef;
import com.miledock.module.appbackend.service.data.model.InsertResult;
import com.miledock.module.appbackend.service.data.model.TableSchema;
import com.miledock.module.appbackend.service.data.model.UpdateCommand;
import com.miledock.framework.common.exception.ErrorCode;
import com.miledock.framework.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 管理端数据预览服务，支持分页查看及按 Schema 校验后的记录增删改。 */
@Service
@RequiredArgsConstructor
public class AppDataPreviewService {
    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;
    private static final JsonNodeFactory NODES = JsonNodeFactory.instance;

    private final AppDataAccess access;
    private final AppDataTableMapper tables;
    private final AppDataRecordMapper records;
    private final DataService data;
    private final JsonMapper json;

    /** 分页预览指定表在指定环境下的记录。 */
    public AppDataRecordPreviewRespVO preview(String centerCode, String tableCode, String envText,
                                              Integer pageValue, Integer pageSizeValue) {
        long ownerId = access.ownerId();
        Long appId = tables.findApplicationId(ownerId, centerCode);
        if (appId == null) {
            throw new ServiceException(AppDataErrors.APP_NOT_FOUND);
        }
        DataEnv env = parseEnv(envText);
        int page = pageValue == null ? 1 : pageValue;
        int pageSize = pageSizeValue == null ? DEFAULT_PAGE_SIZE : pageSizeValue;
        if (page < 1 || pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            throw new ServiceException(AppDataErrors.VALIDATION_ERROR);
        }
        AppDataTableDO table = tables.findByCode(appId, tableCode);
        if (table == null) {
            throw new ServiceException(AppDataErrors.TABLE_NOT_FOUND);
        }
        long total = records.count(appId, table.getId(), env.name(), List.of());
        long offset = (long) (page - 1) * pageSize;
        // 预览按 ID 倒序展示，与默认排序保持一致。
        List<DataRecordRow> rows = records.findPage(appId, table.getId(), env.name(), List.of(),
                offset, pageSize, false);
        List<AppDataRecordPreviewRespVO.RecordItem> items = new ArrayList<>();
        for (DataRecordRow row : rows) {
            JsonNode dataNode = json.readTree(row.getData());
            items.add(new AppDataRecordPreviewRespVO.RecordItem(String.valueOf(row.getId()), dataNode,
                    row.getCreateTime(), row.getUpdateTime()));
        }
        return new AppDataRecordPreviewRespVO(items, total, page, pageSize);
    }

    /** 在指定环境下按 Schema 校验并新增一条记录，同步写入类型化索引。 */
    public AppDataRecordCreateRespVO create(AppDataRecordCreateReqVO request) {
        long ownerId = access.ownerId();
        Long appId = requireAppId(ownerId, request.centerCode());
        DataEnv env = parseEnv(request.env());
        AppDataTableDO table = requireTable(appId, request.tableCode());
        TableSchema schema = TableSchema.parse(json.readTree(table.getSchemaJson()), table.getName());
        Map<String, Object> values = schema.validateRecord(requireObject(request.data(), "data"), "data");
        ObjectNode normalized = schema.toRecordJson(values);
        InsertResult result = data.insert(new DataContext(ownerId, appId, env), table.getTableCode(),
                List.of(normalized));
        return new AppDataRecordCreateRespVO(result.ids().get(0));
    }

    /** 在指定环境下覆盖一条记录的业务数据正文，并同步重建索引。 */
    public AppDataRecordAffectRespVO update(AppDataRecordUpdateReqVO request) {
        long ownerId = access.ownerId();
        Long appId = requireAppId(ownerId, request.centerCode());
        DataEnv env = parseEnv(request.env());
        AppDataTableDO table = requireTable(appId, request.tableCode());
        TableSchema schema = TableSchema.parse(json.readTree(table.getSchemaJson()), table.getName());
        long recordId = parseRecordId(request.id());
        Map<String, Object> values = schema.validateRecord(requireObject(request.data(), "data"), "data");
        ObjectNode normalized = schema.toRecordJson(values);
        List<String> allowFields = new ArrayList<>();
        UpdateCommand command = new UpdateCommand().ids(List.of(recordId));
        for (FieldDef field : schema.fields()) {
            allowFields.add(field.name());
            JsonNode value = normalized.get(field.name());
            // 未出现在规范化正文中的字段视为已清空，显式传 null 以移除旧值。
            command.set(field.name(), value == null ? NODES.nullNode() : value);
        }
        int updated = data.update(new DataContext(ownerId, appId, env), table.getTableCode(),
                command, allowFields);
        if (updated == 0) {
            throw new ServiceException(new ErrorCode(AppDataErrors.TABLE_NOT_FOUND.code(), "记录不存在"));
        }
        return new AppDataRecordAffectRespVO(updated);
    }

    /** 在指定环境下逻辑删除指定记录并同步清理索引。 */
    public AppDataRecordAffectRespVO delete(AppDataRecordDeleteReqVO request) {
        long ownerId = access.ownerId();
        Long appId = requireAppId(ownerId, request.centerCode());
        DataEnv env = parseEnv(request.env());
        AppDataTableDO table = requireTable(appId, request.tableCode());
        List<Long> ids = new ArrayList<>();
        for (String id : request.ids()) {
            ids.add(parseRecordId(id));
        }
        int deleted = data.delete(new DataContext(ownerId, appId, env), table.getTableCode(),
                new DeleteCommand(ids));
        return new AppDataRecordAffectRespVO(deleted);
    }

    private Long requireAppId(long ownerId, String centerCode) {
        Long appId = tables.findApplicationId(ownerId, centerCode);
        if (appId == null) {
            throw new ServiceException(AppDataErrors.APP_NOT_FOUND);
        }
        return appId;
    }

    private AppDataTableDO requireTable(long appId, String tableCode) {
        AppDataTableDO table = tables.findByCode(appId, tableCode);
        if (table == null || table.getStatus() == null || table.getStatus() != 1) {
            throw new ServiceException(AppDataErrors.TABLE_NOT_FOUND);
        }
        return table;
    }

    private DataEnv parseEnv(String envText) {
        try {
            return envText == null || envText.isBlank() ? DataEnv.TEST : DataEnv.valueOf(envText);
        } catch (IllegalArgumentException ex) {
            throw new ServiceException(new ErrorCode(AppDataErrors.VALIDATION_ERROR.code(), "环境只能是 TEST 或 PROD"));
        }
    }

    private ObjectNode requireObject(JsonNode data, String path) {
        if (data == null || !data.isObject()) {
            throw DataValidationException.field(path, "必须是 JSON 对象");
        }
        return (ObjectNode) data;
    }

    private long parseRecordId(String text) {
        if (text == null || !text.matches("[1-9][0-9]{0,18}")) {
            throw DataValidationException.field("id", "记录 ID 格式不合法");
        }
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException ex) {
            throw DataValidationException.field("id", "记录 ID 超出范围");
        }
    }
}
