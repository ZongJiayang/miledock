package com.miledock.module.appbackend.service.data;

import com.miledock.module.appbackend.controller.client.data.vo.AppDataInvokeReqVO;
import com.miledock.module.appbackend.dal.dataobject.AppDataEndpointDO;
import com.miledock.module.appbackend.dal.dataobject.AppDataEndpointVersionDO;
import com.miledock.module.appbackend.dal.dataobject.AppDataTableDO;
import com.miledock.module.appbackend.dal.mapper.AppDataEndpointMapper;
import com.miledock.module.appbackend.dal.mapper.AppDataTableMapper;
import com.miledock.module.appbackend.dal.redis.AppDataRateLimitDAO;
import com.miledock.module.appbackend.enums.AppDataErrors;
import com.miledock.module.appbackend.enums.EndpointStatus;
import com.miledock.module.appbackend.framework.AppDataAccess;
import com.miledock.module.appbackend.framework.DataContext;
import com.miledock.module.appbackend.service.data.endpoint.EndpointExecutor;
import com.miledock.module.appbackend.service.data.endpoint.EndpointResolver;
import com.miledock.module.appbackend.service.data.endpoint.ResolvedEndpoint;
import com.miledock.framework.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.JsonNodeFactory;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/**
 * 已发布接口调用实现：按安全校验链依次验证用户、应用、接口状态与发布快照，
 * 执行环境固定为 PROD，并在进入执行器前完成请求大小与频率限制。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AppDataInvokeServiceImpl implements AppDataInvokeService {
    private static final JsonNodeFactory NODES = JsonNodeFactory.instance;
    /** 单次 invoke 请求体最大 1 MiB。 */
    private static final int MAX_REQUEST_BYTES = 1024 * 1024;

    private final AppDataAccess access;
    private final AppDataTableMapper tables;
    private final AppDataEndpointMapper endpoints;
    private final AppDataRateLimitDAO rateLimit;
    private final EndpointResolver resolver;
    private final EndpointExecutor executor;
    private final JsonMapper json;

    @Override
    public JsonNode invoke(AppDataInvokeReqVO request) {
        // 1. 从登录上下文获取当前用户并校验账号启用状态。
        long ownerId = access.ownerId();
        // 2. 按当前用户与可信 appCode 查询应用，要求未删除且启用。
        AppDataTableMapper.ApplicationState state = tables.findApplicationState(ownerId, request.appCode());
        if (state == null) {
            throw new ServiceException(AppDataErrors.APP_NOT_FOUND);
        }
        if (!"ENABLED".equals(state.status())) {
            throw new ServiceException(AppDataErrors.APP_DISABLED);
        }
        if (!state.endpointsEnabled()) {
            throw new ServiceException(AppDataErrors.ENDPOINTS_PAUSED);
        }
        long appId = state.appId();
        // 3. 应用归属已由 owner_id 条件保证，当前用户即应用所有者。
        // 4. 按 app_id + endpoint_code 查询接口，要求已发布且未禁用。
        AppDataEndpointDO endpoint = endpoints.findByCode(appId, request.endpointCode());
        if (endpoint == null) {
            throw new ServiceException(AppDataErrors.ENDPOINT_NOT_FOUND);
        }
        if (EndpointStatus.DISABLED.name().equals(endpoint.getStatus())) {
            throw new ServiceException(AppDataErrors.ENDPOINT_DISABLED);
        }
        if (endpoint.getPublishedVersion() == null
                || !EndpointStatus.PUBLISHED.name().equals(endpoint.getStatus())) {
            throw new ServiceException(AppDataErrors.ENDPOINT_NOT_PUBLISHED);
        }
        // 5. 根据 published_version 获取不可变发布快照。
        AppDataEndpointVersionDO version = endpoints.findVersion(endpoint.getId(), endpoint.getPublishedVersion());
        if (version == null) {
            throw new ServiceException(AppDataErrors.ENDPOINT_NOT_PUBLISHED);
        }
        JsonNode snapshot = json.readTree(version.getConfigJson());
        JsonNode tableIdNode = snapshot.get("tableId");
        if (tableIdNode == null || !tableIdNode.isNumber() || tableIdNode.asLong() != endpoint.getTableId()) {
            throw new ServiceException(AppDataErrors.TABLE_NOT_FOUND);
        }
        AppDataTableDO table = tables.get(appId, endpoint.getTableId());
        if (table == null || table.getStatus() == null || table.getStatus() != 1) {
            throw new ServiceException(AppDataErrors.TABLE_NOT_FOUND);
        }
        // 已发布配置若依赖当前 Schema 已删除的字段或索引，按执行失败拒绝，不降级执行。
        ResolvedEndpoint resolved;
        try {
            resolved = resolver.resolveSnapshot(snapshot, table);
        } catch (ServiceException ex) {
            throw new ServiceException(AppDataErrors.EXECUTION_ERROR);
        }
        JsonNode data = request.data() == null ? NODES.objectNode() : request.data();
        if (json.writeValueAsBytes(data).length > MAX_REQUEST_BYTES) {
            throw new ServiceException(AppDataErrors.LIMIT_EXCEEDED);
        }
        // 7～9. 服务端固定 PROD 环境，频率限制后按发布配置构造的受控计划执行。
        if (!rateLimit.reserve(ownerId, appId, request.endpointCode())) {
            throw new ServiceException(AppDataErrors.RATE_LIMITED);
        }
        long started = System.nanoTime();
        try {
            JsonNode result = executor.execute(DataContext.prod(ownerId, appId), resolved, data);
            log.info("appData invoke appId={} endpoint={} userId={} elapsedMs={} success=true",
                    appId, request.endpointCode(), ownerId, elapsed(started));
            return result;
        } catch (ServiceException ex) {
            log.info("appData invoke appId={} endpoint={} userId={} elapsedMs={} success=false code={}",
                    appId, request.endpointCode(), ownerId, elapsed(started), ex.error().code());
            throw ex;
        }
    }

    private long elapsed(long started) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
    }
}
