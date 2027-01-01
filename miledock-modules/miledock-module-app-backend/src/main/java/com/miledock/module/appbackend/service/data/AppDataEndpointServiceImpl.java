package com.miledock.module.appbackend.service.data;

import com.miledock.module.appbackend.controller.client.data.vo.AppDataEndpointRespVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataEndpointRollbackReqVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataEndpointSaveReqVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataEndpointTestReqVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataEndpointTestRespVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataEndpointVersionRespVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataEndpointsStateRespVO;
import com.miledock.module.appbackend.dal.dataobject.AppDataEndpointDO;
import com.miledock.module.appbackend.dal.dataobject.AppDataEndpointVersionDO;
import com.miledock.module.appbackend.dal.dataobject.AppDataTableDO;
import com.miledock.module.appbackend.dal.mapper.AppDataEndpointMapper;
import com.miledock.module.appbackend.dal.mapper.AppDataTableMapper;
import com.miledock.module.appbackend.enums.AppDataErrors;
import com.miledock.module.appbackend.enums.EndpointOp;
import com.miledock.module.appbackend.enums.EndpointStatus;
import com.miledock.module.appbackend.framework.AppDataAccess;
import com.miledock.module.appbackend.framework.DataContext;
import com.miledock.module.appbackend.service.data.endpoint.EndpointExecutor;
import com.miledock.module.appbackend.service.data.endpoint.EndpointResolver;
import com.miledock.module.appbackend.service.data.endpoint.ResolvedEndpoint;
import com.miledock.framework.common.exception.ErrorCode;
import com.miledock.framework.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.JsonNodeFactory;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/** 接口配置管理实现：草稿保存、TEST 调试、发布快照、回滚与禁用。 */
@Service
@RequiredArgsConstructor
public class AppDataEndpointServiceImpl implements AppDataEndpointService {
    private static final JsonNodeFactory NODES = JsonNodeFactory.instance;
    private static final Pattern ENDPOINT_CODE = Pattern.compile("[a-z][A-Za-z0-9]{0,47}");
    private static final Pattern TABLE_CODE = Pattern.compile("[a-z][A-Za-z0-9]{0,47}");
    /** 单次接口请求体最大 1 MiB。 */
    private static final int MAX_REQUEST_BYTES = 1024 * 1024;
    /** 单次测试最多执行 50 条写入。 */
    private static final int MAX_CONFIG_BYTES = 32 * 1024;

    private final AppDataAccess access;
    private final AppDataTableMapper tables;
    private final AppDataEndpointMapper endpoints;
    private final EndpointResolver resolver;
    private final EndpointExecutor executor;
    private final JsonMapper json;

    @Override
    public List<AppDataEndpointRespVO> list(String centerCode) {
        long ownerId = access.ownerId();
        Long appId = tables.findApplicationId(ownerId, centerCode);
        if (appId == null) {
            return List.of();
        }
        List<AppDataEndpointRespVO> result = new ArrayList<>();
        for (AppDataEndpointDO endpoint : endpoints.list(appId)) {
            AppDataTableDO table = tables.get(appId, endpoint.getTableId());
            result.add(toResp(endpoint, table));
        }
        return result;
    }

    @Override
    public AppDataEndpointRespVO get(String centerCode, String endpointCode) {
        long ownerId = access.ownerId();
        Long appId = requireAppId(ownerId, centerCode);
        AppDataEndpointDO endpoint = requireEndpoint(appId, endpointCode);
        return toResp(endpoint, tables.get(appId, endpoint.getTableId()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AppDataEndpointRespVO save(AppDataEndpointSaveReqVO request) {
        long ownerId = access.ownerId();
        requireCode(request.endpointCode(), ENDPOINT_CODE);
        requireCode(request.tableCode(), TABLE_CODE);
        EndpointOp op;
        try {
            op = EndpointOp.valueOf(request.op());
        } catch (IllegalArgumentException ex) {
            throw invalid("不支持的操作类型");
        }
        JsonNode config = request.config() == null ? NODES.objectNode() : request.config();
        if (!config.isObject() || config.toString().getBytes(StandardCharsets.UTF_8).length > MAX_CONFIG_BYTES) {
            throw new ServiceException(AppDataErrors.LIMIT_EXCEEDED);
        }
        String appName = AppDataAccess.normalizeAppName(
                request.appName() == null || request.appName().isBlank() ? request.centerCode() : request.appName());
        Long appId = tables.ensureApplication(ownerId, request.centerCode(), UUID.randomUUID().toString(), appName);
        if (appId == null || tables.findApplicationId(ownerId, request.centerCode()) == null) {
            throw new ServiceException(AppDataErrors.APP_DISABLED);
        }
        AppDataTableDO table = tables.findByCode(appId, request.tableCode());
        if (table == null || table.getStatus() == null || table.getStatus() != 1) {
            throw new ServiceException(AppDataErrors.TABLE_NOT_FOUND);
        }
        String name = request.name().strip();
        // 保存草稿时即执行与发布相同的严格校验，尽早暴露配置错误。
        resolver.resolve(table, op, config);
        AppDataEndpointDO existing = endpoints.findByCode(appId, request.endpointCode());
        if (existing == null) {
            Long endpointId = endpoints.insert(appId, table.getId(), request.endpointCode(), name, op.name(),
                    config.toString(), ownerId);
            return toResp(endpoints.findById(appId, endpointId), table);
        }
        endpoints.updateDraft(appId, existing.getId(), table.getId(), name, op.name(), config.toString(), ownerId);
        return toResp(endpoints.findById(appId, existing.getId()), table);
    }

    @Override
    public AppDataEndpointTestRespVO test(AppDataEndpointTestReqVO request) {
        long ownerId = access.ownerId();
        Long appId = requireAppId(ownerId, request.centerCode());
        AppDataEndpointDO endpoint = requireEndpoint(appId, request.endpointCode());
        AppDataTableDO table = tables.get(appId, endpoint.getTableId());
        if (table == null || table.getStatus() == null || table.getStatus() != 1) {
            throw new ServiceException(AppDataErrors.TABLE_NOT_FOUND);
        }
        EndpointOp op = EndpointOp.valueOf(endpoint.getOp());
        long started = System.nanoTime();
        try {
            JsonNode config = json.readTree(endpoint.getDraftConfig());
            if (!config.isObject()) {
                config = NODES.objectNode();
            }
            ResolvedEndpoint resolved = resolver.resolve(table, op, config);
            JsonNode data = request.data() == null ? NODES.objectNode() : request.data();
            if (json.writeValueAsBytes(data).length > MAX_REQUEST_BYTES) {
                throw new ServiceException(AppDataErrors.LIMIT_EXCEEDED);
            }
            // 管理端调试固定使用 TEST 环境，不接受客户端指定环境。
            JsonNode result = executor.execute(DataContext.test(ownerId, appId), resolved, data);
            return new AppDataEndpointTestRespVO(true, result, null, elapsed(started));
        } catch (ServiceException ex) {
            return new AppDataEndpointTestRespVO(false, null, ex.getMessage(), elapsed(started));
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AppDataEndpointRespVO publish(String centerCode, String endpointCode) {
        long ownerId = access.ownerId();
        Long appId = requireAppId(ownerId, centerCode);
        AppDataEndpointDO found = requireEndpoint(appId, endpointCode);
        // 锁接口行，避免并发发布产生重复版本号或覆盖当前版本。
        AppDataEndpointDO endpoint = endpoints.lockById(appId, found.getId());
        AppDataTableDO table = tables.get(appId, endpoint.getTableId());
        EndpointOp op = EndpointOp.valueOf(endpoint.getOp());
        JsonNode config = json.readTree(endpoint.getDraftConfig());
        ResolvedEndpoint resolved = resolver.resolve(table, op, config);
        int nextVersion = endpoints.maxVersion(endpoint.getId()) + 1;
        JsonNode snapshot = resolver.buildSnapshot(table.getId(), op, config);
        endpoints.insertVersion(endpoint.getId(), nextVersion,
                table.getSchemaVersion() == null ? 1 : table.getSchemaVersion(),
                snapshot.toString(), ownerId);
        endpoints.updatePublished(appId, endpoint.getId(), nextVersion, EndpointStatus.PUBLISHED.name(), ownerId);
        return toResp(endpoints.findById(appId, endpoint.getId()), table);
    }

    @Override
    public List<AppDataEndpointVersionRespVO> versions(String centerCode, String endpointCode) {
        long ownerId = access.ownerId();
        Long appId = requireAppId(ownerId, centerCode);
        AppDataEndpointDO endpoint = requireEndpoint(appId, endpointCode);
        List<AppDataEndpointVersionRespVO> result = new ArrayList<>();
        for (AppDataEndpointVersionDO version : endpoints.listVersions(endpoint.getId())) {
            JsonNode snapshot = json.readTree(version.getConfigJson());
            result.add(new AppDataEndpointVersionRespVO(version.getVersion(), version.getSchemaVersion(),
                    snapshot, version.getPublishBy(), version.getPublishTime()));
        }
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AppDataEndpointRespVO rollback(AppDataEndpointRollbackReqVO request) {
        long ownerId = access.ownerId();
        Long appId = requireAppId(ownerId, request.centerCode());
        AppDataEndpointDO found = requireEndpoint(appId, request.endpointCode());
        AppDataEndpointDO endpoint = endpoints.lockById(appId, found.getId());
        AppDataEndpointVersionDO target = endpoints.findVersion(endpoint.getId(), request.version());
        if (target == null) {
            throw new ServiceException(AppDataErrors.ENDPOINT_NOT_FOUND);
        }
        JsonNode snapshot = json.readTree(target.getConfigJson());
        AppDataTableDO table = tables.get(appId, endpoint.getTableId());
        EndpointOp op = EndpointOp.valueOf(endpoint.getOp());
        // 回滚前重新校验历史配置对当前 Schema 与索引仍有效。
        resolver.resolve(table, op, snapshot.path("config"));
        int nextVersion = endpoints.maxVersion(endpoint.getId()) + 1;
        endpoints.insertVersion(endpoint.getId(), nextVersion,
                table.getSchemaVersion() == null ? 1 : table.getSchemaVersion(),
                snapshot.toString(), ownerId);
        endpoints.updatePublished(appId, endpoint.getId(), nextVersion, EndpointStatus.PUBLISHED.name(), ownerId);
        return toResp(endpoints.findById(appId, endpoint.getId()), table);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AppDataEndpointRespVO disable(String centerCode, String endpointCode) {
        long ownerId = access.ownerId();
        Long appId = requireAppId(ownerId, centerCode);
        AppDataEndpointDO found = requireEndpoint(appId, endpointCode);
        endpoints.lockById(appId, found.getId());
        endpoints.updatePublished(appId, found.getId(), found.getPublishedVersion(),
                EndpointStatus.DISABLED.name(), ownerId);
        return toResp(endpoints.findById(appId, found.getId()), null);
    }

    @Override
    public AppDataEndpointsStateRespVO state(String centerCode) {
        long ownerId = access.ownerId();
        AppDataTableMapper.ApplicationState state = requireState(ownerId, centerCode);
        return buildState(state.appId(), state.endpointsEnabled(), 0);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AppDataEndpointsStateRespVO enableAll(String centerCode) {
        long ownerId = access.ownerId();
        AppDataTableMapper.ApplicationState state = requireState(ownerId, centerCode);
        // 1. 发布所有待发布草稿（含已发布后改过草稿的接口），任一校验失败整批回滚，避免半发布状态。
        int publishedNow = 0;
        for (AppDataEndpointDO endpoint : endpoints.list(state.appId())) {
            if (needsPublish(endpoint)) {
                publish(centerCode, endpoint.getEndpointCode());
                publishedNow++;
            }
        }
        // 2. 全部发布成功后打开总开关，HTML 应用随即可以调用已发布接口。
        tables.updateEndpointsEnabled(state.appId(), true, ownerId);
        return buildState(state.appId(), true, publishedNow);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AppDataEndpointsStateRespVO toggle(String centerCode, boolean enabled) {
        long ownerId = access.ownerId();
        AppDataTableMapper.ApplicationState state = requireState(ownerId, centerCode);
        tables.updateEndpointsEnabled(state.appId(), enabled, ownerId);
        return buildState(state.appId(), enabled, 0);
    }

    private AppDataTableMapper.ApplicationState requireState(long ownerId, String centerCode) {
        AppDataTableMapper.ApplicationState state = tables.findApplicationStateByCenter(ownerId, centerCode);
        if (state == null) {
            throw new ServiceException(AppDataErrors.APP_NOT_FOUND);
        }
        return state;
    }

    private AppDataEndpointsStateRespVO buildState(long appId, boolean enabled, int publishedNow) {
        int published = 0;
        int draft = 0;
        int disabled = 0;
        List<AppDataEndpointDO> all = endpoints.list(appId);
        for (AppDataEndpointDO endpoint : all) {
            if (EndpointStatus.DISABLED.name().equals(endpoint.getStatus())) {
                disabled++;
                continue;
            }
            // 待发布数包含从未发布的草稿，也包含已发布后修改过草稿的接口，前端据此提示一键发布范围。
            if (needsPublish(endpoint)) {
                draft++;
            } else {
                published++;
            }
        }
        return new AppDataEndpointsStateRespVO(enabled, published, draft, disabled, all.size(), publishedNow);
    }

    /** 判断接口草稿是否待发布：已禁用不参与；从未发布或草稿与当前发布快照不一致都视为待发布。 */
    private boolean needsPublish(AppDataEndpointDO endpoint) {
        if (EndpointStatus.DISABLED.name().equals(endpoint.getStatus())) {
            return false;
        }
        if (endpoint.getPublishedVersion() == null) {
            return true;
        }
        AppDataEndpointVersionDO version = endpoints.findVersion(endpoint.getId(), endpoint.getPublishedVersion());
        if (version == null) {
            return true;
        }
        try {
            JsonNode publishedConfig = json.readTree(version.getConfigJson()).path("config");
            JsonNode draftConfig = json.readTree(endpoint.getDraftConfig());
            return !publishedConfig.equals(draftConfig);
        } catch (Exception ex) {
            return true;
        }
    }

    private long requireAppId(long ownerId, String centerCode) {
        Long appId = tables.findApplicationId(ownerId, centerCode);
        if (appId == null) {
            throw new ServiceException(AppDataErrors.APP_NOT_FOUND);
        }
        return appId;
    }

    private AppDataEndpointDO requireEndpoint(long appId, String endpointCode) {
        AppDataEndpointDO endpoint = endpoints.findByCode(appId, endpointCode);
        if (endpoint == null) {
            throw new ServiceException(AppDataErrors.ENDPOINT_NOT_FOUND);
        }
        return endpoint;
    }

    private void requireCode(String value, Pattern pattern) {
        if (value == null || !pattern.matcher(value).matches()) {
            throw invalid("标识格式不合法");
        }
    }

    private long elapsed(long started) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
    }

    private AppDataEndpointRespVO toResp(AppDataEndpointDO endpoint, AppDataTableDO table) {
        JsonNode draft = endpoint.getDraftConfig() == null ? NODES.objectNode()
                : json.readTree(endpoint.getDraftConfig());
        String tableCode = table == null ? null : table.getTableCode();
        return new AppDataEndpointRespVO(endpoint.getEndpointCode(), endpoint.getName(), tableCode,
                endpoint.getOp(), draft, endpoint.getPublishedVersion(), endpoint.getStatus(),
                endpoint.getUpdateTime());
    }

    private ServiceException invalid(String message) {
        return new ServiceException(new ErrorCode(AppDataErrors.VALIDATION_ERROR.code(), message));
    }
}
