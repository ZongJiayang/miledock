package com.miledock.module.appbackend.service.data;

import static tools.jackson.databind.DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY;
import static tools.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS;
import static tools.jackson.databind.DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS;

import com.miledock.framework.common.exception.ErrorCode;
import com.miledock.framework.common.exception.ServiceException;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataBundleImportReqVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataBundleImportRespVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataEndpointSaveReqVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataTableImportReqVO;
import com.miledock.module.appbackend.dal.dataobject.AppDataEndpointDO;
import com.miledock.module.appbackend.dal.dataobject.AppDataTableDO;
import com.miledock.module.appbackend.dal.mapper.AppDataEndpointMapper;
import com.miledock.module.appbackend.dal.mapper.AppDataTableMapper;
import com.miledock.module.appbackend.enums.AppDataErrors;
import com.miledock.module.appbackend.framework.AppDataAccess;
import com.miledock.module.appbackend.service.data.model.TableSchema;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** 校验并原子导入 AI 配置，复用虚拟表和接口草稿的写入规则。 */
@Service
@RequiredArgsConstructor
public class AppDataBundleService {
    private static final Set<String> BUNDLE_KEYS = Set.of("version", "tables", "endpoints");
    private static final Set<String> ENDPOINT_KEYS = Set.of("endpointCode", "name", "tableCode", "op", "config");
    private static final int MAX_TABLES = 20;
    private static final int MAX_ENDPOINTS = 50;

    private final AppDataAccess access;
    private final AppDataTableMapper tables;
    private final AppDataEndpointMapper endpoints;
    private final AppDataTableService tableService;
    private final AppDataEndpointService endpointService;
    private final Validator validator;
    private final JsonMapper json;

    /**
     * 在同一事务内创建数据表及接口草稿。已有同名且相同的定义直接复用，任一导入失败时整体回滚。
     *
     * @param request 目标应用与配置原文
     * @return 导入或复用的表和接口编码
     * @throws ServiceException 配置不合法、超限、引用缺失、同名定义冲突或应用访问校验失败
     */
    @Transactional(rollbackFor = Exception.class)
    public AppDataBundleImportRespVO importBundle(AppDataBundleImportReqVO request) {
        long owner = access.ownerId();
        JsonNode bundle = parseBundle(request.bundleJson());
        Map<String, TableSchema> schemas = new LinkedHashMap<>();
        for (JsonNode entry : bundle.path("tables")) {
            TableSchema schema = TableSchema.parse(entry, null);
            if (schemas.putIfAbsent(schema.tableCode(), schema) != null) {
                throw invalid("数据表标识重复：" + schema.tableCode());
            }
        }
        Map<String, AppDataEndpointSaveReqVO> drafts = new LinkedHashMap<>();
        for (JsonNode entry : bundle.path("endpoints")) {
            AppDataEndpointSaveReqVO draft = parseEndpoint(entry, request);
            if (drafts.putIfAbsent(draft.endpointCode(), draft) != null) {
                throw invalid("接口标识重复：" + draft.endpointCode());
            }
        }

        String appName = AppDataAccess.normalizeAppName(
                request.appName() == null || request.appName().isBlank() ? request.centerCode() : request.appName());
        // 复用应用登记的行锁，使查重与其他数据表和草稿写入按应用串行。
        Long appId = tables.ensureApplication(owner, request.centerCode(), UUID.randomUUID().toString(), appName);
        if (appId == null) {
            throw new ServiceException(AppDataErrors.APP_DISABLED);
        }
        for (TableSchema schema : schemas.values()) {
            AppDataTableDO existing = tables.findByCode(appId, schema.tableCode());
            if (existing == null) {
                tableService.importSchema(new AppDataTableImportReqVO(request.centerCode(), appName, schema.toJson()));
            } else if (!TableSchema.parse(readJson(existing.getSchemaJson()), existing.getName()).toJson()
                    .equals(schema.toJson())) {
                throw conflict("数据表 " + schema.tableCode() + " 已存在且定义不同，请更换标识或在「数据表」中修改");
            }
        }
        for (AppDataEndpointSaveReqVO draft : drafts.values()) {
            AppDataTableDO table = tables.findByCode(appId, draft.tableCode());
            if (table == null || !Integer.valueOf(1).equals(table.getStatus())) {
                throw new ServiceException(new ErrorCode(404,
                        "接口 " + draft.endpointCode() + " 引用的数据表不可用：" + draft.tableCode()));
            }
            AppDataEndpointDO existing = endpoints.findByCode(appId, draft.endpointCode());
            if (existing == null) {
                try {
                    endpointService.save(draft);
                } catch (ServiceException ex) {
                    throw new ServiceException(new ErrorCode(ex.error().code(),
                            "接口 " + draft.endpointCode() + "：" + ex.getMessage()));
                }
            } else if (!table.getId().equals(existing.getTableId()) || !draft.name().strip().equals(existing.getName())
                    || !draft.op().equals(existing.getOp())
                    || !draft.config().equals(readJson(existing.getDraftConfig()))) {
                throw conflict("接口 " + draft.endpointCode() + " 已存在且草稿不同，请更换标识或在「接口配置」中修改");
            }
        }
        return new AppDataBundleImportRespVO(List.copyOf(schemas.keySet()), List.copyOf(drafts.keySet()));
    }

    /**
     * 解析并校验导入格式的版本、顶层字段和条目数量，无写入操作。
     *
     * @param text 用户粘贴的配置原文
     * @return 已通过外层结构校验的 JSON 对象
     * @throws ServiceException JSON 无效、格式错误或条目数超限
     */
    private JsonNode parseBundle(String text) {
        JsonNode root = readJson(text);
        if (root == null || !root.isObject() || root.size() != BUNDLE_KEYS.size()
                || !root.propertyNames().containsAll(BUNDLE_KEYS)
                || !root.path("version").isInt() || root.path("version").intValue() != 1
                || !root.path("tables").isArray() || !root.path("endpoints").isArray()) {
            throw invalid("配置必须包含 version: 1、tables 数组和 endpoints 数组");
        }
        int tableCount = root.path("tables").size();
        int endpointCount = root.path("endpoints").size();
        if (tableCount + endpointCount == 0) {
            throw invalid("配置中至少包含一张数据表或一个接口");
        }
        if (tableCount > MAX_TABLES || endpointCount > MAX_ENDPOINTS) {
            throw new ServiceException(AppDataErrors.LIMIT_EXCEEDED);
        }
        return root;
    }

    /**
     * 将导入项转换成现有接口保存请求并执行参数校验，无写入操作。
     *
     * @param entry 单个接口对象
     * @param request 提供所属应用的外层请求
     * @return 已通过请求参数校验的接口草稿
     * @throws ServiceException 接口参数缺失、格式错误或包含不支持的顶层字段
     */
    private AppDataEndpointSaveReqVO parseEndpoint(JsonNode entry, AppDataBundleImportReqVO request) {
        if (!entry.isObject() || entry.size() != ENDPOINT_KEYS.size()
                || !entry.propertyNames().containsAll(ENDPOINT_KEYS) || !entry.path("config").isObject()) {
            throw invalid("每个接口须包含 endpointCode、name、tableCode、op 和 config 对象");
        }
        AppDataEndpointSaveReqVO draft = new AppDataEndpointSaveReqVO(request.centerCode(), request.appName(),
                entry.path("endpointCode").stringValue(), entry.path("name").stringValue(),
                entry.path("tableCode").stringValue(), entry.path("op").stringValue(), entry.path("config"));
        Set<ConstraintViolation<AppDataEndpointSaveReqVO>> errors = validator.validate(draft);
        if (!errors.isEmpty()) {
            throw invalid(errors.iterator().next().getMessage());
        }
        return draft;
    }

    /**
     * 读取 JSON 并保留数字精度，拒绝重复属性或额外的 JSON 值。
     *
     * @param text 待读取的 JSON 文本
     * @return JSON 节点
     * @throws ServiceException JSON 无法解析
     */
    private JsonNode readJson(String text) {
        try {
            return json.readerFor(JsonNode.class)
                    .with(USE_BIG_DECIMAL_FOR_FLOATS, FAIL_ON_READING_DUP_TREE_KEY, FAIL_ON_TRAILING_TOKENS)
                    .readValue(text);
        } catch (JacksonException ex) {
            throw invalid("配置不是有效的 JSON，请检查语法和重复属性");
        }
    }

    /**
     * 构造可返回给用户的配置校验错误。
     *
     * @param message 配置错误提示
     * @return HTTP 400 业务异常
     */
    private ServiceException invalid(String message) {
        return new ServiceException(new ErrorCode(400, message));
    }

    /**
     * 构造同名资源的冲突响应。
     *
     * @param message 发生冲突的资源及处理提示
     * @return HTTP 409 业务异常
     */
    private ServiceException conflict(String message) {
        return new ServiceException(new ErrorCode(409, message));
    }
}
