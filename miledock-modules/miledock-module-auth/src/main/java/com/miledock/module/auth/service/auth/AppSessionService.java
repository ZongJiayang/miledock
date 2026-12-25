package com.miledock.module.auth.service.auth;

import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_401;
import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_403;
import static com.miledock.framework.common.util.ServiceExceptionUtil.exception;

import cn.dev33.satoken.session.SaTerminalInfo;
import cn.dev33.satoken.stp.StpLogic;
import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.stp.parameter.SaLoginParameter;
import com.miledock.module.auth.api.account.AccountApi;
import com.miledock.module.auth.api.account.dto.AccountSubjectDTO;
import com.miledock.module.auth.api.app.dto.AppScopeDTO;
import com.miledock.module.auth.controller.client.auth.vo.LoginRespVO;
import com.miledock.module.auth.controller.open.vo.TokenVerifyRespVO;
import com.miledock.module.auth.dal.dataobject.LoginPolicyDO;
import com.miledock.module.auth.dal.dataobject.SessionSubjectDO;
import com.miledock.module.auth.dal.mapper.AccountMapper;
import com.miledock.module.auth.dal.mapper.LoginPolicyMapper;
import com.miledock.module.auth.dal.redis.RefreshTokenDAO;
import com.miledock.module.auth.service.account.AuthenticatedSubject;
import com.miledock.module.auth.service.app.AppService;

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
    private static final String POLICY_ID = "auth.policyId";
    private static final String AUTH_TYPE = "auth.authType";

    private final AppService apps;
    private final AccountApi accounts;
    private final AccountMapper accountMapper;
    private final LoginPolicyMapper policies;
    private final RefreshTokenDAO refreshTokens;
    private final Instant cutover;

    public AppSessionService(AppService apps, AccountApi accounts,
                             AccountMapper accountMapper, LoginPolicyMapper policies, RefreshTokenDAO refreshTokens,
                             @Value("${miledock.auth.legacy-system-issued-before:}") String cutover) {
        this.apps = apps;
        this.accounts = accounts;
        this.accountMapper = accountMapper;
        this.policies = policies;
        this.refreshTokens = refreshTokens;
        this.cutover = cutover.isBlank() ? null : Instant.parse(cutover);
    }

    /** 供仍由 User 模块管理生命周期的既有平台账号签发应用会话。 */
    public void login(long userId, AppScopeDTO app) {
        StpUtil.login(userId, appParameters(app));
    }

    /** 为 Auth 托管的业务身份签发绑定账号及身份版本的应用会话。 */
    public void login(long userId, AppScopeDTO app, AccountSubjectDTO subject) {
        StpUtil.login(userId, subjectParameters(app, subject));
    }

    /** 签发新会话前复核应用、策略和业务身份，并限制令牌有效期。 */
    public LoginRespVO issue(AppScopeDTO app, LoginPolicyDO policy, AuthenticatedSubject auth) {
        AccountSubjectDTO association = auth.association();
        SessionSubjectDO subject = accountMapper.findSessionSubject(association.accountSubjectId(),
                association.accountSessionVersion(), association.subjectSessionVersion());
        if (!app.equals(apps.getEnabledScope(app.appCode())) || subject == null
                || association.accountId() != subject.accountId()
                || !auth.businessSubjectId().equals(subject.subjectId())
                || !policies.isEnabled(app.id(), policy.id(), policy.authType(), subject)) {
            throw exception(HTTP_403);
        }
        long now = Instant.now().getEpochSecond();
        RefreshTokenDAO.State state = new RefreshTokenDAO.State(app.sessionVersion(), policy.id(),
                association.accountId(), association.accountSubjectId(), association.accountSessionVersion(),
                association.subjectSessionVersion(), now, now + policy.refreshTokenTtl());
        return issuePair(app, policy, subject, state, policy.refreshTokenTtl());
    }

    /** 轮换刷新令牌并重新核对应用、策略及身份权限，保留首次登录确定的续签截止时间。 */
    public LoginRespVO refresh(String appCode, String refreshToken) {
        AppScopeDTO app = apps.getEnabledScope(appCode);
        if (app == null) {
            throw exception(HTTP_401);
        }
        RefreshTokenDAO.State state = refreshTokens.consume(app.id(), refreshToken);
        if (state == null || state.appVersion() != app.sessionVersion()) {
            throw exception(HTTP_401);
        }
        LoginPolicyDO policy = policies.findEnabledById(app.id(), state.policyId());
        SessionSubjectDO subject = accountMapper.findSessionSubject(state.accountSubjectId(),
                state.accountVersion(), state.subjectVersion());
        if (policy == null || subject == null || state.accountId() != subject.accountId()
                || !policy.subjectSource().equals(subject.subjectSource())
                || !policy.subjectScope().equals(subject.subjectScope())
                || !policy.subjectType().equals(subject.subjectType())) {
            throw exception(HTTP_401);
        }
        long expiresAt = Math.min(state.expiresAt(), state.issuedAt() + policy.refreshTokenTtl());
        long remaining = expiresAt - Instant.now().getEpochSecond();
        if (remaining <= 0) {
            throw exception(HTTP_401);
        }
        RefreshTokenDAO.State next = new RefreshTokenDAO.State(state.appVersion(), state.policyId(),
                state.accountId(), state.accountSubjectId(), state.accountVersion(), state.subjectVersion(),
                state.issuedAt(), expiresAt);
        return issuePair(app, policy, subject, next, remaining);
    }

    private LoginRespVO issuePair(AppScopeDTO app, LoginPolicyDO policy, SessionSubjectDO subject,
                                  RefreshTokenDAO.State state, long refreshExpiresIn) {
        long userId = principal(subject);
        StpLogic logic = StpUtil.getStpLogic();
        long globalTimeout = logic.getConfigOrGlobal().getTimeout();
        long timeout = globalTimeout > 0 ? Math.min(globalTimeout, policy.accessTokenTtl()) : policy.accessTokenTtl();
        String refreshToken = refreshTokens.issue(app.id(), state, refreshExpiresIn);
        String token = logic.createLoginSession(userId,
                subjectParameters(app, state.accountSubjectId(), state.accountVersion(), state.subjectVersion())
                .setTimeout(timeout).setTerminalExtra(POLICY_ID, policy.id())
                .setTerminalExtra(AUTH_TYPE, policy.authType()));
        return new LoginRespVO(token, logic.getTokenTimeout(token), refreshToken, refreshExpiresIn);
    }

    /** 读取请求中的访问令牌并返回有效身份，验票不更新会话有效期。 */
    public TokenVerifyRespVO verify(String appCode) {
        StpLogic logic = StpUtil.getStpLogic();
        String token = logic.getTokenValue();
        if (token == null || token.isBlank() || token.length() > 256 || logic.getLoginIdByToken(token) == null) {
            throw exception(HTTP_401);
        }
        AppScopeDTO app = apps.getEnabledScope(appCode);
        SaTerminalInfo terminal = logic.getTerminalInfoByToken(token);
        if (app == null || terminal == null || !matchesApp(terminal, app)) {
            throw exception(HTTP_403);
        }
        SessionSubjectDO subject = policySubject(terminal, app);
        if (subject == null) {
            throw exception(HTTP_403);
        }
        return new TokenVerifyRespVO(app.appCode(), subject.accountId(), subject.accountSubjectId(),
                subject.subjectSource(), subject.subjectScope(), subject.subjectType(), subject.subjectId());
    }

    private SaLoginParameter subjectParameters(AppScopeDTO app, AccountSubjectDTO subject) {
        return subjectParameters(app, subject.accountSubjectId(), subject.accountSessionVersion(),
                subject.subjectSessionVersion());
    }

    private SaLoginParameter subjectParameters(AppScopeDTO app, long subjectId, long accountVersion, long subjectVersion) {
        return appParameters(app)
                .setTerminalExtra(SUBJECT_ID, subjectId)
                .setTerminalExtra(SUBJECT_VERSION, subjectVersion)
                .setTerminalExtra(ACCOUNT_VERSION, accountVersion);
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
        Object policyId = terminal.getExtra(POLICY_ID);
        boolean hasSubject = subjectId != null || subjectVersion != null || accountVersion != null;
        if (appId == null && appVersion == null && !hasSubject && policyId == null) {
            return AppService.SYSTEM.equals(appCode) && legacyWindowOpen()
                    && terminal.getCreateTime() < cutover.toEpochMilli();
        }
        if (!matchesApp(terminal, app)) {
            return false;
        }
        if (policyId != null) {
            return policySubject(terminal, app) != null;
        }
        return !hasSubject || positiveNumber(subjectId) && positiveNumber(subjectVersion) && positiveNumber(accountVersion)
                && accounts.allowsSession(((Number) subjectId).longValue(),
                        ((Number) accountVersion).longValue(), ((Number) subjectVersion).longValue());
    }

    private SessionSubjectDO policySubject(SaTerminalInfo terminal, AppScopeDTO app) {
        Object policyId = terminal.getExtra(POLICY_ID);
        Object authType = terminal.getExtra(AUTH_TYPE);
        Object subjectId = terminal.getExtra(SUBJECT_ID);
        Object accountVersion = terminal.getExtra(ACCOUNT_VERSION);
        Object subjectVersion = terminal.getExtra(SUBJECT_VERSION);
        if (!positiveNumber(policyId) || !(authType instanceof String authTypeCode) || !positiveNumber(subjectId)
                || !positiveNumber(accountVersion) || !positiveNumber(subjectVersion)) {
            return null;
        }
        SessionSubjectDO subject = accountMapper.findSessionSubject(((Number) subjectId).longValue(),
                ((Number) accountVersion).longValue(), ((Number) subjectVersion).longValue());
        return subject != null && policies.isEnabled(app.id(), ((Number) policyId).longValue(), authTypeCode, subject)
                ? subject : null;
    }

    private long principal(SessionSubjectDO subject) {
        // 平台用户沿用业务主键，其他身份使用负数账号主键，避免与平台 RBAC 主体重叠。
        if ("USER".equals(subject.subjectSource()) && "DEFAULT".equals(subject.subjectScope())
                && "PLATFORM_USER".equals(subject.subjectType())) {
            try {
                long platformUserId = Long.parseLong(subject.subjectId());
                if (platformUserId > 0 && Long.toString(platformUserId).equals(subject.subjectId())) {
                    return platformUserId;
                }
            } catch (NumberFormatException ignored) {
                // 业务关联主键格式异常时拒绝签发平台用户会话。
            }
            throw exception(HTTP_403);
        }
        return -subject.accountId();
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

    private boolean matchesApp(SaTerminalInfo terminal, AppScopeDTO app) {
        return matches(terminal.getExtra(APP_ID), app.id())
                && matches(terminal.getExtra(APP_VERSION), app.sessionVersion());
    }

    private boolean positiveNumber(Object value) {
        return (value instanceof Integer || value instanceof Long) && ((Number) value).longValue() > 0;
    }
}
