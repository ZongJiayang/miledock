package com.miledock.module.auth.service.app;

import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.*;
import static com.miledock.framework.common.util.ServiceExceptionUtil.exception;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.miledock.framework.common.enums.CommonStatusEnum;
import com.miledock.framework.common.model.CurrentUser;
import com.miledock.framework.common.page.PageParam;
import com.miledock.framework.common.page.PageResult;
import com.miledock.module.auth.api.app.dto.AppScopeDTO;
import com.miledock.module.auth.controller.admin.app.vo.*;
import com.miledock.module.auth.dal.dataobject.AppDO;
import com.miledock.module.auth.dal.dataobject.AppLoginPolicyDO;
import com.miledock.module.auth.dal.mapper.AppMapper;
import com.miledock.module.auth.dal.mapper.LoginPolicyMapper;
import com.miledock.module.auth.enums.LoginAuthType;
import com.miledock.module.auth.enums.LoginIdentityType;
import com.miledock.module.auth.framework.AuthAppRoutes;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** 管理应用登记与运行时应用状态。 */
@Service
@RequiredArgsConstructor
public class AppServiceImpl implements AppService {
    private final AppMapper apps;
    private final LoginPolicyMapper policies;
    private final CurrentUser currentUser;

    @Override
    public PageResult<AppRespVO> page(PageParam query) {
        Page<AppDO> result = apps.selectPage(new Page<>(query.getPageNo(), query.getPageSize()),
                Wrappers.<AppDO>lambdaQuery().orderByAsc(AppDO::getId));
        return new PageResult<>(result.getRecords().stream().map(this::toResponse).toList(), result.getTotal());
    }

    @Override
    public AppRespVO get(long id) {
        return toResponse(requireApp(apps.selectById(id)));
    }

    @Override
    public long create(AppCreateReqVO request) {
        AppDO app = new AppDO();
        app.setAppKey(request.getAppCode());
        app.setName(request.getName().strip());
        app.setDescription(request.getDescription());
        app.setSubjectSource("MILEDOCK");
        app.setSubjectScope("DEFAULT");
        app.setSubjectType("PLATFORM_USER");
        app.setLifecycleManager("AUTH");
        app.setSessionVersion(1L);
        app.setStatus(CommonStatusEnum.DISABLED);
        apps.insert(app);
        return app.getId();
    }

    @Override
    public void update(AppUpdateReqVO request) {
        int changed = apps.updateDetails(request.getId(), request.getName().strip(), request.getDescription(), currentUser.id());
        if (changed == 0) {
            throw exception(HTTP_404);
        }
    }

    @Override
    @Transactional
    public void updateStatus(AppStatusReqVO request) {
        AppDO app = requireApp(apps.lockById(request.getId()));
        if (request.getStatus() == CommonStatusEnum.DISABLED && BUILTIN_APP_KEY.equals(app.getAppKey())) {
            throw exception(HTTP_400);
        }
        if (request.getStatus() == CommonStatusEnum.ENABLED && !AuthAppRoutes.isBound(app.getAppKey())) {
            throw exception(HTTP_400);
        }
        if (request.getStatus() != app.getStatus()) {
            apps.updateStatus(app.getId(), request.getStatus(), currentUser.id());
            if (request.getStatus() == CommonStatusEnum.DISABLED) {
                apps.revokeSessions(app.getId(), currentUser.id());
            }
        }
    }

    @Override
    public List<AppLoginPolicyRespVO> listLoginPolicies(long appId) {
        requireApp(apps.selectById(appId));
        return policies.listConfigurable(appId).stream()
                .map(policy -> new AppLoginPolicyRespVO(policy.code(), policy.name(), policy.authType(),
                        policy.identityType(), policy.configurable(), policy.accessTokenTtl(),
                        policy.refreshTokenTtl(), policy.status()))
                .toList();
    }

    @Override
    @Transactional
    public void saveLoginPolicy(AppLoginPolicyReqVO request) {
        AppDO app = requireApp(apps.lockById(request.appId()));
        if (!allowedIdentityType(request.authType(), request.identityType())) {
            throw exception(HTTP_400);
        }
        // 内置应用的默认密码策略承载后台登录，禁止停用或改换身份类型。
        if (BUILTIN_APP_KEY.equals(app.getAppKey()) && PASSWORD_POLICY_CODE.equals(request.code())) {
            AppLoginPolicyDO existing = policies.findByCode(app.getId(), request.code());
            if (existing == null || !existing.configurable()) {
                throw exception(HTTP_400);
            }
            if (request.status() != CommonStatusEnum.ENABLED
                    || request.authType() != LoginAuthType.PASSWORD
                    || request.identityType() != LoginIdentityType.USERNAME) {
                throw exception(HTTP_400);
            }
        }
        AppLoginPolicyDO policy = new AppLoginPolicyDO(request.code(), request.name().strip(), request.authType(),
                request.identityType(), true, request.accessTokenTtl(), request.refreshTokenTtl(), request.status());
        Long actor = currentUser.id();
        // 关键配置变化时旧策略行软删并递增版本，旧挑战和会话不会随策略重启而恢复。
        policies.retireChangedConfig(app.getId(), policy, actor);
        if (policies.saveConfig(app.getId(), policy, actor) == 0) {
            throw exception(HTTP_400);
        }
    }

    private boolean allowedIdentityType(LoginAuthType authType, LoginIdentityType identityType) {
        return switch (authType) {
            case PASSWORD -> identityType == LoginIdentityType.USERNAME;
            case OTP -> identityType.supportsCode();
            case LARK, TUJI -> identityType == LoginIdentityType.OPEN_ID;
        };
    }

    @Override
    public AppScopeDTO getEnabledScope(String appCode) {
        if (!AuthAppRoutes.isBound(appCode)) {
            return null;
        }
        AppDO app = apps.selectOne(Wrappers.<AppDO>lambdaQuery()
                .eq(AppDO::getAppKey, appCode).eq(AppDO::getStatus, CommonStatusEnum.ENABLED));
        Long sessionVersion = app == null ? null : app.getSessionVersion();
        return app == null ? null : new AppScopeDTO(app.getId(), app.getAppKey(),
                app.getSubjectSource(), app.getSubjectScope(), app.getSubjectType(),
                sessionVersion == null ? 1L : sessionVersion);
    }

    private AppDO requireApp(AppDO app) {
        if (app == null) {
            throw exception(HTTP_404);
        }
        return app;
    }

    private AppRespVO toResponse(AppDO app) {
        String code = app.getAppKey();
        return new AppRespVO(app.getId(), code, app.getName(), app.getDescription(), app.getStatus(),
                BUILTIN_APP_KEY.equals(code), AuthAppRoutes.isBound(code), app.getSessionVersion(),
                app.getCreateTime(), app.getUpdateTime());
    }
}
