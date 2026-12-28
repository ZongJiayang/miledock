package com.miledock.module.auth.service.app;

import com.miledock.framework.common.page.PageParam;
import com.miledock.framework.common.page.PageResult;
import com.miledock.module.auth.api.app.dto.AppScopeDTO;
import com.miledock.module.auth.controller.admin.app.vo.*;

import java.util.List;

/** 管理应用登记并查询可签发会话的应用范围。 */
public interface AppService {
    /** 内置平台应用编码。 */
    String BUILTIN_APP_KEY = "MILEDOCK";

    /** 内置密码登录策略编码。 */
    String PASSWORD_POLICY_CODE = "PASSWORD";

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

    /** 查询应用的登录策略及有效期配置。 */
    List<AppLoginPolicyRespVO> listLoginPolicies(long appId);

    /** 保存应用的认证方式、登录标识及令牌有效期。 */
    void saveLoginPolicy(AppLoginPolicyReqVO request);

    /** 查询已启用且绑定路由的应用，无法接入时返回空。 */
    AppScopeDTO getEnabledScope(String appCode);
}
