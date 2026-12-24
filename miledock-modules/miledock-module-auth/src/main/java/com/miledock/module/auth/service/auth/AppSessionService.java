package com.miledock.module.auth.service.auth;

import cn.dev33.satoken.session.SaTerminalInfo;
import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.stp.parameter.SaLoginParameter;
import com.miledock.module.auth.api.account.AccountApi;
import com.miledock.module.auth.api.account.dto.AccountSubjectDTO;
import com.miledock.module.auth.api.app.dto.AppScopeDTO;
import com.miledock.module.auth.service.app.AppService;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;

/** 将应用和身份版本存入单个登录终端，并在每次资源访问时校验。 */
@Service
public class AppSessionService {
    private static final String APP_ID = "auth.appId";
    private static final String APP_VERSION = "auth.appVersion";
    private static final String SUBJECT_ID = "auth.subjectId";
    private static final String SUBJECT_VERSION = "auth.subjectVersion";
    private static final String ACCOUNT_VERSION = "auth.accountVersion";

    private final AppService apps;
    private final AccountApi accounts;
    private final Instant cutover;

    public AppSessionService(AppService apps, String cutover) {
        this(apps, null, cutover);
    }

    @Autowired
    public AppSessionService(AppService apps, AccountApi accounts,
                             @Value("${miledock.auth.legacy-system-issued-before:}") String cutover) {
        this.apps = apps;
        this.accounts = accounts;
        this.cutover = cutover.isBlank() ? null : Instant.parse(cutover);
    }

    /** 供仍由 User 模块管理生命周期的既有平台账号签发应用会话。 */
    public void login(long userId, AppScopeDTO app) {
        StpUtil.login(userId, appParameters(app));
    }

    /** 为 Auth 托管的业务身份签发绑定账号及身份版本的应用会话。 */
    public void login(long userId, AppScopeDTO app, AccountSubjectDTO subject) {
        StpUtil.login(userId, appParameters(app)
                .setTerminalExtra(SUBJECT_ID, subject.accountSubjectId())
                .setTerminalExtra(SUBJECT_VERSION, subject.subjectSessionVersion())
                .setTerminalExtra(ACCOUNT_VERSION, subject.accountSessionVersion()));
    }

    /** 检查当前令牌能否访问服务端指定应用。 */
    public boolean allows(String appCode) {
        if (appCode == null) {
            return false;
        }
        AppScopeDTO app = apps.getEnabledScope(appCode);
        SaTerminalInfo terminal = StpUtil.getStpLogic().getTerminalInfo();
        if (app == null || terminal == null) {
            return false;
        }
        Object appId = terminal.getExtra(APP_ID);
        Object appVersion = terminal.getExtra(APP_VERSION);
        Object subjectId = terminal.getExtra(SUBJECT_ID);
        Object subjectVersion = terminal.getExtra(SUBJECT_VERSION);
        Object accountVersion = terminal.getExtra(ACCOUNT_VERSION);
        boolean hasSubject = subjectId != null || subjectVersion != null || accountVersion != null;
        if (appId == null && appVersion == null && !hasSubject) {
            return AppService.SYSTEM.equals(appCode) && legacyWindowOpen()
                    && terminal.getCreateTime() < cutover.toEpochMilli();
        }
        if (!matches(appId, app.id()) || !matches(appVersion, app.sessionVersion())) {
            return false;
        }
        return !hasSubject || accounts != null
                && positiveNumber(subjectId) && positiveNumber(subjectVersion) && positiveNumber(accountVersion)
                && accounts.allowsSession(((Number) subjectId).longValue(),
                        ((Number) accountVersion).longValue(), ((Number) subjectVersion).longValue());
    }

    /** 旧终端仅在有限的 system 迁移窗口内可用。 */
    public boolean legacyWindowOpen() {
        if (cutover == null) {
            return false;
        }
        long seconds = StpUtil.getStpLogic().getConfigOrGlobal().getTimeout();
        Instant now = Instant.now();
        return seconds > 0 && !now.isBefore(cutover) && now.minusSeconds(seconds).isBefore(cutover);
    }

    private SaLoginParameter appParameters(AppScopeDTO app) {
        return new SaLoginParameter().setIsShare(false)
                .setTerminalExtra(APP_ID, app.id()).setTerminalExtra(APP_VERSION, app.sessionVersion());
    }

    private boolean matches(Object value, long expected) {
        return positiveNumber(value) && ((Number) value).longValue() == expected;
    }

    private boolean positiveNumber(Object value) {
        return (value instanceof Integer || value instanceof Long) && ((Number) value).longValue() > 0;
    }
}
