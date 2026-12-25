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

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** 管理应用登记与运行时应用状态。 */
@Service
@RequiredArgsConstructor
public class AppServiceImpl implements AppService {
    private final AppMapper apps;
    private final LoginPolicyMapper policies;
    private final AuthAppRoutes routes;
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
        if (request.getStatus() == CommonStatusEnum.DISABLED && SYSTEM.equals(app.getAppKey())) {
            throw exception(HTTP_400);
        }
        if (request.getStatus() == CommonStatusEnum.ENABLED && !routes.isBound(app.getAppKey())) {
            throw exception(HTTP_400);
        }
        if (request.getStatus() != app.getStatus()) {
            apps.updateStatus(app.getId(), request.getStatus(), currentUser.id());
        }
    }

    @Override
    public List<AppLoginPolicyRespVO> listLoginPolicies(long appId) {
        requireApp(apps.selectById(appId));
        return policies.listConfigurable(appId).stream().map(policy -> {
            List<LoginIdentityType> identityTypes = Arrays.stream(policy.identityTypes().split(","))
                    .filter(type -> !type.isEmpty()).map(LoginIdentityType::valueOf).toList();
            return new AppLoginPolicyRespVO(policy.code(), policy.name(), policy.authType(), policy.subjectSource(),
                    policy.subjectScope(), policy.subjectType(), identityTypes, policy.accessTokenTtl(),
                    policy.refreshTokenTtl(), policy.status());
        }).toList();
    }

    @Override
    @Transactional
    public void saveLoginPolicy(AppLoginPolicyReqVO request) {
        AppDO app = requireApp(apps.lockById(request.appId()));
        Set<LoginIdentityType> identityTypes = request.identityTypes();
        boolean valid = switch (request.authType()) {
            case PASSWORD -> identityTypes.equals(Set.of(LoginIdentityType.USERNAME));
            case OTP -> identityTypes.stream().allMatch(LoginIdentityType::supportsCode);
            case LARK, TUJI -> identityTypes.equals(Set.of(LoginIdentityType.OPEN_ID));
        };
        if (!valid) {
            throw exception(HTTP_400);
        }
        // 后台依赖内置应用的默认密码入口，保留现有平台身份绑定。
        if (SYSTEM.equals(app.getAppKey()) && "password".equals(request.code())
                && (request.status() != CommonStatusEnum.ENABLED || request.authType() != LoginAuthType.PASSWORD
                    || !"USER".equals(request.subjectSource()) || !"DEFAULT".equals(request.subjectScope())
                    || !"PLATFORM_USER".equals(request.subjectType()))) {
            throw exception(HTTP_400);
        }
        String types = identityTypes.stream().sorted().map(Enum::name).collect(Collectors.joining(","));
        AppLoginPolicyDO policy = new AppLoginPolicyDO(request.code(), request.name().strip(), request.authType(),
                request.subjectSource(), request.subjectScope(), request.subjectType(), types,
                request.accessTokenTtl(), request.refreshTokenTtl(), request.status());
        Long actor = currentUser.id();
        // 身份范围、渠道或状态变化时换用新策略主键，旧挑战和会话不会随策略重启而恢复。
        policies.retireChangedConfig(app.getId(), policy, actor);
        if (policies.saveConfig(app.getId(), policy, actor) == 0) {
            throw exception(HTTP_400);
        }
    }

    @Override
    public AppScopeDTO getEnabledScope(String appCode) {
        if (!routes.isBound(appCode)) {
            return null;
        }
        AppDO app = apps.selectOne(Wrappers.<AppDO>lambdaQuery()
                .eq(AppDO::getAppKey, appCode).eq(AppDO::getStatus, CommonStatusEnum.ENABLED));
        return app == null ? null : new AppScopeDTO(app.getId(), app.getAppKey(), app.getSessionVersion());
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
                SYSTEM.equals(code), routes.isBound(code), app.getCreateTime(), app.getUpdateTime());
    }
}
