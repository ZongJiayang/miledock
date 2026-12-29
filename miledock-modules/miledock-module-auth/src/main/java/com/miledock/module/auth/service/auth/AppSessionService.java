package com.miledock.module.auth.service.auth;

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
import com.miledock.module.auth.controller.client.auth.vo.UserInfoRespVO;
import com.miledock.module.auth.controller.open.vo.TokenVerifyRespVO;
import com.miledock.module.auth.dal.dataobject.AuthSessionDO;
import com.miledock.module.auth.dal.dataobject.LoginPolicyDO;
import com.miledock.module.auth.dal.dataobject.SessionSubjectDO;
import com.miledock.module.auth.dal.mapper.AccountMapper;
import com.miledock.module.auth.dal.mapper.AuthSessionMapper;
import com.miledock.module.auth.dal.mapper.LoginPolicyMapper;
import com.miledock.module.auth.dal.redis.LoginChallengeDAO;
import com.miledock.module.auth.dal.redis.RefreshTokenDAO;
import com.miledock.module.auth.framework.AuthAppRoutes;
import com.miledock.module.auth.service.account.AuthenticatedSubject;
import com.miledock.module.auth.service.app.AppService;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/** 将应用、策略和身份版本存入登录终端，并在每次资源访问时校验。 */
@Service
public class AppSessionService {
    private static final String APP_ID = "auth.appId";
    private static final String SESSION_ID = "auth.sessionId";
    private static final String SUBJECT_ID = "auth.subjectId";
    private static final String SUBJECT_VERSION = "auth.subjectVersion";
    private static final String ACCOUNT_VERSION = "auth.accountVersion";
    private static final String APP_VERSION = "auth.appVersion";
    private static final String POLICY_ID = "auth.policyId";
    private static final String POLICY_VERSION = "auth.policyVersion";
    private static final String AUTH_TYPE = "auth.authType";

    private final AppService apps;
    private final AccountApi accounts;
    private final AccountMapper accountMapper;
    private final LoginPolicyMapper policies;
    private final RefreshTokenDAO refreshTokens;
    private final AuthSessionMapper sessions;

    public AppSessionService(AppService apps, AccountApi accounts, AccountMapper accountMapper,
                             LoginPolicyMapper policies, RefreshTokenDAO refreshTokens, AuthSessionMapper sessions) {
        this.apps = apps;
        this.accounts = accounts;
        this.accountMapper = accountMapper;
        this.policies = policies;
        this.refreshTokens = refreshTokens;
        this.sessions = sessions;
    }

    /** 为 Auth 托管的业务身份签发绑定账号及身份版本的应用会话。 */
    public LoginRespVO issue(AppScopeDTO app, LoginPolicyDO policy, AuthenticatedSubject auth) {
        AccountSubjectDTO association = auth.association();
        SessionSubjectDO subject = accountMapper.findSessionSubject(association.accountSubjectId(),
                association.accountSessionVersion(), association.subjectSessionVersion());
        if (!app.equals(apps.getEnabledScope(app.appCode())) || subject == null
                || association.accountId() != subject.accountId()
                || !auth.businessSubjectId().equals(subject.subjectId())
                || !policies.isEnabled(app.id(), policy.id(), policy.policyVersion(), policy.authType().name(), subject)) {
            throw exception(HTTP_403);
        }
        long now = Instant.now().getEpochSecond();
        RefreshTokenDAO.State state = new RefreshTokenDAO.State(policy.id(), policy.policyVersion(),
                association.accountId(), association.accountSubjectId(), association.accountSessionVersion(),
                association.subjectSessionVersion(), app.sessionVersion(), now, now + policy.refreshTokenTtl());
        return issuePair(app, policy, subject, state, policy.refreshTokenTtl());
    }

    /** 轮换刷新令牌并重新核对应用、策略及身份权限，保留首次登录确定的续签截止时间。 */
    public LoginRespVO refresh(String appCode, String refreshToken) {
        AppScopeDTO app = apps.getEnabledScope(appCode);
        if (app == null) {
            throw exception(HTTP_403);
        }
        RefreshTokenDAO.State state = refreshTokens.consume(app.id(), refreshToken);
        if (state == null) {
            throw exception(HTTP_403);
        }
        LoginPolicyDO policy = policies.findEnabledById(app.id(), state.policyId());
        SessionSubjectDO subject = accountMapper.findSessionSubject(state.accountSubjectId(),
                state.accountVersion(), state.subjectVersion());
        // 应用会话版本已递增（停用或删除）时旧刷新状态失效，须重新登录。
        if (state.appVersion() != app.sessionVersion()
                || !sessions.isActive(currentSessionId(), state.appVersion())) {
            throw exception(HTTP_403);
        }
        if (policy == null || policy.policyVersion() != state.policyVersion()
                || subject == null || state.accountId() != subject.accountId()
                || !app.subjectSource().equals(subject.subjectSource())
                || !app.subjectScope().equals(subject.subjectScope())
                || !app.subjectType().equals(subject.subjectType())) {
            throw exception(HTTP_403);
        }
        long expiresAt = Math.min(state.expiresAt(), state.issuedAt() + policy.refreshTokenTtl());
        long remaining = expiresAt - Instant.now().getEpochSecond();
        if (remaining <= 0) {
            throw exception(HTTP_403);
        }
        RefreshTokenDAO.State next = new RefreshTokenDAO.State(state.policyId(), state.policyVersion(),
                state.accountId(), state.accountSubjectId(), state.accountVersion(), state.subjectVersion(),
                state.appVersion(), state.issuedAt(), expiresAt);
        return issuePair(app, policy, subject, next, remaining);
    }

    private LoginRespVO issuePair(AppScopeDTO app, LoginPolicyDO policy, SessionSubjectDO subject,
                                  RefreshTokenDAO.State state, long refreshExpiresIn) {
        long userId = principal(subject);
        StpLogic logic = StpUtil.getStpLogic();
        long globalTimeout = logic.getConfigOrGlobal().getTimeout();
        long timeout = globalTimeout > 0 ? Math.min(globalTimeout, policy.accessTokenTtl()) : policy.accessTokenTtl();
        String sessionId = LoginChallengeDAO.randomValue();
        String refreshToken = refreshTokens.issue(app.id(), state, refreshExpiresIn);
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        sessions.insertSession(new AuthSessionDO(0, state.accountId(), app.id(), state.accountSubjectId(),
                state.policyId(), sessionId, "ACTIVE", state.accountVersion(), state.subjectVersion(),
                state.appVersion(), now.plusSeconds(timeout), now.plusSeconds(refreshExpiresIn), null, null));
        String token = logic.createLoginSession(userId,
                subjectParameters(app, sessionId, state.accountSubjectId(), state.accountVersion(), state.subjectVersion())
                        .setTerminalExtra(APP_VERSION, state.appVersion())
                        .setTimeout(timeout)
                        .setTerminalExtra(POLICY_ID, policy.id())
                        .setTerminalExtra(POLICY_VERSION, policy.policyVersion())
                        .setTerminalExtra(AUTH_TYPE, policy.authType().name()));
        return new LoginRespVO(token, logic.getTokenTimeout(token), refreshToken, refreshExpiresIn);
    }

    /** 读取请求中的访问令牌并返回有效身份，验票不更新会话有效期。 */
    public TokenVerifyRespVO verify(String appCode) {
        SessionSubjectDO subject = currentSubject();
        AppScopeDTO app = apps.getEnabledScope(appCode);
        if (app == null || !app.equals(currentApp())) {
            throw exception(HTTP_403);
        }
        sessions.updateActiveTime(currentSessionId());
        return new TokenVerifyRespVO(app.appCode(), subject.accountId(), subject.accountSubjectId(),
                subject.subjectSource(), subject.subjectScope(), subject.subjectType(), subject.subjectId());
    }

    /** 返回当前登录账号与业务身份。 */
    public UserInfoRespVO currentUserInfo() {
        SessionSubjectDO subject = currentSubject();
        return new UserInfoRespVO(subject.accountId(), subject.accountSubjectId(),
                subject.subjectSource(), subject.subjectScope(), subject.subjectType(), subject.subjectId());
    }

    /** 退出当前会话，撤销服务端会话记录并返回当前登录账号。 */
    public Long logout() {
        StpLogic logic = StpUtil.getStpLogic();
        Object loginId = logic.getLoginIdDefaultNull();
        sessions.revokeSession(currentSessionId(), "LOGOUT", null);
        logic.logout();
        return loginId instanceof Number number ? number.longValue() : null;
    }

    /** 检查当前令牌能否访问服务端指定应用。 */
    public boolean allows(String appCode) {
        if (appCode == null) {
            return false;
        }
        AppScopeDTO app = apps.getEnabledScope(appCode);
        SaTerminalInfo terminal = StpUtil.getStpLogic().getTerminalInfo();
        if (app == null || terminal == null || !matchesApp(terminal, app)) {
            return false;
        }
        Object appId = terminal.getExtra(APP_ID);
        Object subjectId = terminal.getExtra(SUBJECT_ID);
        Object subjectVersion = terminal.getExtra(SUBJECT_VERSION);
        Object accountVersion = terminal.getExtra(ACCOUNT_VERSION);
        Object policyId = terminal.getExtra(POLICY_ID);
        boolean hasSubject = subjectId != null || subjectVersion != null || accountVersion != null;
        if (appId == null && !hasSubject && policyId == null) {
            return false;
        }
        if (policyId != null) {
            SessionSubjectDO subject = policySubject(terminal, app);
            Long appVersion = positiveLong(terminal.getExtra(APP_VERSION));
            return subject != null && appVersion != null && appVersion == app.sessionVersion()
                    && sessions.isActive(sessionId(terminal), appVersion);
        }
        return !hasSubject || positiveNumber(subjectId) && positiveNumber(subjectVersion) && positiveNumber(accountVersion)
                && accounts.allowsSession(((Number) subjectId).longValue(),
                        ((Number) accountVersion).longValue(), ((Number) subjectVersion).longValue());
    }

    private SessionSubjectDO currentSubject() {
        StpLogic logic = StpUtil.getStpLogic();
        String token = logic.getTokenValue();
        if (token == null || token.isBlank() || token.length() > 256 || logic.getLoginIdByToken(token) == null) {
            throw exception(HTTP_403);
        }
        SaTerminalInfo terminal = logic.getTerminalInfoByToken(token);
        AppScopeDTO app = currentApp();
        Long appVersion = terminal == null ? null : positiveLong(terminal.getExtra(APP_VERSION));
        // 应用版本须与当前应用版本一致，停用递增后旧令牌立即失效。
        if (terminal == null || app == null || appVersion == null || appVersion != app.sessionVersion()
                || !matchesApp(terminal, app) || !sessions.isActive(sessionId(terminal), appVersion)) {
            throw exception(HTTP_403);
        }
        SessionSubjectDO subject = policySubject(terminal, app);
        if (subject == null) {
            throw exception(HTTP_403);
        }
        return subject;
    }

    private AppScopeDTO currentApp() {
        String appCode = AuthAppRoutes.currentAppCode();
        return appCode == null ? null : apps.getEnabledScope(appCode);
    }

    private String currentSessionId() {
        SaTerminalInfo terminal = StpUtil.getStpLogic().getTerminalInfo();
        return terminal == null ? "" : sessionId(terminal);
    }

    private String sessionId(SaTerminalInfo terminal) {
        Object sessionId = terminal.getExtra(SESSION_ID);
        return sessionId instanceof String id ? id : "";
    }

    private SessionSubjectDO policySubject(SaTerminalInfo terminal, AppScopeDTO app) {
        Object policyId = terminal.getExtra(POLICY_ID);
        Object policyVersion = terminal.getExtra(POLICY_VERSION);
        Object authType = terminal.getExtra(AUTH_TYPE);
        Object subjectId = terminal.getExtra(SUBJECT_ID);
        Object accountVersion = terminal.getExtra(ACCOUNT_VERSION);
        Object subjectVersion = terminal.getExtra(SUBJECT_VERSION);
        if (app == null || !positiveNumber(policyId) || !positiveNumber(policyVersion)
                || !(authType instanceof String authTypeCode) || !positiveNumber(subjectId)
                || !positiveNumber(accountVersion) || !positiveNumber(subjectVersion)) {
            return null;
        }
        Long appVersion = positiveLong(terminal.getExtra(APP_VERSION));
        if (appVersion == null || appVersion != app.sessionVersion()) {
            return null;
        }
        SessionSubjectDO subject = accountMapper.findSessionSubject(((Number) subjectId).longValue(),
                ((Number) accountVersion).longValue(), ((Number) subjectVersion).longValue());
        return subject != null && policies.isEnabled(app.id(), ((Number) policyId).longValue(),
                ((Number) policyVersion).longValue(), authTypeCode, subject) ? subject : null;
    }

    private long principal(SessionSubjectDO subject) {
        // 平台身份（PLATFORM_USER）沿用 sys_user 主键，其他身份使用负数账号主键，避免与平台 RBAC 主体重叠。
        if (AppService.BUILTIN_APP_KEY.equals(subject.subjectSource()) && "DEFAULT".equals(subject.subjectScope())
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

    private SaLoginParameter subjectParameters(AppScopeDTO app, String sessionId, long subjectId,
                                               long accountVersion, long subjectVersion) {
        return appParameters(app)
                .setTerminalExtra(SESSION_ID, sessionId)
                .setTerminalExtra(SUBJECT_ID, subjectId)
                .setTerminalExtra(SUBJECT_VERSION, subjectVersion)
                .setTerminalExtra(ACCOUNT_VERSION, accountVersion);
    }

    private SaLoginParameter appParameters(AppScopeDTO app) {
        return new SaLoginParameter().setIsShare(false).setTerminalExtra(APP_ID, app.id());
    }

    private boolean matches(Object value, long expected) {
        return positiveNumber(value) && ((Number) value).longValue() == expected;
    }

    private boolean matchesApp(SaTerminalInfo terminal, AppScopeDTO app) {
        return app != null && matches(terminal.getExtra(APP_ID), app.id());
    }

    private boolean positiveNumber(Object value) {
        return positiveLong(value) != null;
    }

    private Long positiveLong(Object value) {
        return value instanceof Number number && number.longValue() > 0 ? number.longValue() : null;
    }
}
