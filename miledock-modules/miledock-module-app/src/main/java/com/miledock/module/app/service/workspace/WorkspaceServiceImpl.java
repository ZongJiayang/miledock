package com.miledock.module.app.service.workspace;

import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_400;
import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_403;
import static com.miledock.framework.common.util.ServiceExceptionUtil.exception;
import static com.miledock.framework.common.util.ServiceExceptionUtil.require;

import com.miledock.framework.common.model.CurrentUser;
import com.miledock.module.app.controller.client.workspace.vo.WorkspaceRespVO;
import com.miledock.module.app.dal.mapper.WorkspaceMapper;
import com.miledock.module.system.api.permission.PermissionApi;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 校验并按账号保存工作区快照，读取与写入均限定在当前账号范围内。 */
@Service
@Slf4j
@RequiredArgsConstructor
public class WorkspaceServiceImpl implements WorkspaceService {

    private final CurrentUser currentUser;
    private final PermissionApi permissions;
    private final WorkspaceMapper workspaces;
    private final JsonMapper json;

    @Override
    public WorkspaceRespVO get() {
        WorkspaceRespVO snapshot = workspaces.findByOwner(ownerId());
        return snapshot == null ? WorkspaceRespVO.empty() : snapshot;
    }

    @Override
    public boolean save(String payload) {
        // 快照整体入库，仅要求是合法 JSON 对象，字段级校验由前端恢复流程负责。
        JsonNode tree;
        try {
            tree = json.readTree(payload);
        } catch (RuntimeException cause) {
            log.warn("工作区快照 JSON 解析失败：{}", cause.getMessage());
            throw exception(HTTP_400);
        }
        require(tree != null && tree.isObject(), HTTP_400);
        return workspaces.save(ownerId(), payload) != null;
    }

    private long ownerId() {
        // 平台用户登录 ID 为正数，拒绝将其他业务身份的登录 ID 当成快照所有者。
        Long userId = currentUser.id();
        require(userId != null && userId > 0 && permissions.isEnabledUser(userId), HTTP_403);
        return userId;
    }
}
