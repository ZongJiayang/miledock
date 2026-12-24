package com.miledock.module.auth.service.app;

import com.miledock.framework.common.page.PageParam;
import com.miledock.framework.common.page.PageResult;
import com.miledock.module.auth.api.app.dto.AppScopeDTO;
import com.miledock.module.auth.controller.admin.app.vo.*;

/** 管理应用登记并查询可签发会话的应用范围。 */
public interface AppService {
    String SYSTEM = "system";

    /** 分页查询应用登记。 */
    PageResult<AppRespVO> page(PageParam query);

    /** 查询应用登记详情。 */
    AppRespVO get(long id);

    /** 登记默认停用的应用。 */
    long create(AppCreateReqVO request);

    /** 更新应用名称和说明。 */
    void update(AppUpdateReqVO request);

    /** 更新启停状态，停用时撤销旧版本的应用会话。 */
    void updateStatus(AppStatusReqVO request);

    /** 查询已启用且绑定路由的应用，无法接入时返回空。 */
    AppScopeDTO getEnabledScope(String appCode);
}
