package com.miledock.module.app.service.workspace;

import com.miledock.module.app.controller.client.workspace.vo.WorkspaceRespVO;

/** 当前账号工作区快照的读取与保存。 */
public interface WorkspaceService {

    /**
     * 查询当前账号的工作区快照，供登录后恢复桌面布局。
     *
     * @return 快照内容与版本；从未保存时 payload 为空
     */
    WorkspaceRespVO get();

    /**
     * 以最新内容整体替换当前账号的快照。
     *
     * @param payload 工作区 JSON 快照，格式与前端备份一致
     * @return 是否保存成功
     */
    boolean save(String payload);
}
