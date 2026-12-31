package com.miledock.module.appbackend.service.data.endpoint;

import com.miledock.module.appbackend.dal.dataobject.AppDataTableDO;
import com.miledock.module.appbackend.enums.AppDataErrors;
import com.miledock.module.appbackend.enums.EndpointOp;
import com.miledock.module.appbackend.service.data.model.TableSchema;
import com.miledock.framework.common.exception.ErrorCode;
import com.miledock.framework.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** 接口配置解析器：把表定义与原始配置解析为受控执行计划，供保存、测试、发布与调用复用。 */
@Component
@RequiredArgsConstructor
public class EndpointResolver {
    private final EndpointValidator validator;
    private final JsonMapper json;

    /** 使用指定虚拟表与操作类型解析草稿配置。 */
    public ResolvedEndpoint resolve(AppDataTableDO table, EndpointOp op, JsonNode config) {
        if (table == null || table.getStatus() == null || table.getStatus() != 1) {
            throw new ServiceException(AppDataErrors.TABLE_NOT_FOUND);
        }
        TableSchema schema = TableSchema.parse(json.readTree(table.getSchemaJson()), table.getName());
        EndpointPlan plan = validator.validate(config, op, schema);
        return new ResolvedEndpoint(table.getTableCode(), schema, op, plan, config);
    }

    /** 解析发布快照中的配置，快照结构固定为 { op, tableId, config }。 */
    public ResolvedEndpoint resolveSnapshot(JsonNode snapshot, AppDataTableDO table) {
        if (snapshot == null || !snapshot.isObject()) {
            throw invalid("发布快照格式不合法");
        }
        JsonNode opNode = snapshot.get("op");
        if (opNode == null || !opNode.isString()) {
            throw invalid("发布快照缺少操作类型");
        }
        EndpointOp op;
        try {
            op = EndpointOp.valueOf(opNode.stringValue());
        } catch (IllegalArgumentException ex) {
            throw invalid("发布快照操作类型不受支持");
        }
        JsonNode config = snapshot.get("config");
        if (config == null || !config.isObject()) {
            throw invalid("发布快照缺少接口配置");
        }
        return resolve(table, op, config);
    }

    /** 构造不可变发布快照对象。 */
    public JsonNode buildSnapshot(long tableId, EndpointOp op, JsonNode config) {
        ObjectNode root = json.createObjectNode();
        root.put("op", op.name());
        root.put("tableId", tableId);
        root.set("config", config);
        return root;
    }

    private ServiceException invalid(String message) {
        return new ServiceException(new ErrorCode(AppDataErrors.VALIDATION_ERROR.code(), message));
    }
}
