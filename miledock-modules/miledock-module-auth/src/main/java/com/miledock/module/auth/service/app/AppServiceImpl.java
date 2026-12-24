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
import com.miledock.module.auth.dal.mapper.AppMapper;
import com.miledock.module.auth.framework.AuthAppRoutes;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 管理应用登记与运行时应用状态。 */
@Service
@RequiredArgsConstructor
public class AppServiceImpl implements AppService {
    private final AppMapper apps;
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
        app.setAppKey(request.appCode());
        app.setName(request.name().strip());
        app.setDescription(request.description());
        app.setStatus(CommonStatusEnum.DISABLED);
        apps.insert(app);
        return app.getId();
    }

    @Override
    public void update(AppUpdateReqVO request) {
        int changed = apps.updateDetails(request.id(), request.name().strip(), request.description(), currentUser.id());
        if (changed == 0) {
            throw exception(HTTP_404);
        }
    }

    @Override
    @Transactional
    public void updateStatus(AppStatusReqVO request) {
        AppDO app = requireApp(apps.lockById(request.id()));
        if (request.status() == CommonStatusEnum.DISABLED && SYSTEM.equals(app.getAppKey())) {
            throw exception(HTTP_400);
        }
        if (request.status() == CommonStatusEnum.ENABLED && !routes.isBound(app.getAppKey())) {
            throw exception(HTTP_400);
        }
        if (request.status() != app.getStatus()) {
            apps.updateStatus(app.getId(), request.status(), currentUser.id());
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
