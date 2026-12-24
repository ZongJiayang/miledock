package com.miledock.server;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import cn.dev33.satoken.config.SaTokenConfig;
import cn.dev33.satoken.session.SaTerminalInfo;
import cn.dev33.satoken.stp.StpLogic;
import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.stp.parameter.SaLoginParameter;

import com.miledock.module.auth.api.app.dto.AppScopeDTO;
import com.miledock.module.auth.service.app.AppService;
import com.miledock.module.auth.service.auth.AppSessionService;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.time.Instant;

/** 验证应用令牌的旧会话兼容范围和独立版本。 */
class AppSessionServiceTest {
    private static final AppScopeDTO SYSTEM = new AppScopeDTO(1, "system", 1);
    private static final AppScopeDTO SECOND = new AppScopeDTO(2, "fixture", 1);

    private final AppService apps = mock(AppService.class);
    private final StpLogic logic = mock(StpLogic.class);
    private final SaTerminalInfo terminal = new SaTerminalInfo();

    @Test
    void legacyFallbackOnlyAdmitsSystemTokensIssuedBeforeCutover() {
        Instant cutover = Instant.ofEpochMilli(Instant.now().minusSeconds(5).toEpochMilli());
        AppSessionService sessions = new AppSessionService(apps, cutover.toString());
        when(apps.getEnabledScope("system")).thenReturn(SYSTEM);
        when(apps.getEnabledScope("fixture")).thenReturn(SECOND);
        when(logic.getConfigOrGlobal()).thenReturn(new SaTokenConfig().setTimeout(3600));
        when(logic.getTerminalInfo()).thenReturn(terminal);

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getStpLogic).thenReturn(logic);
            terminal.setCreateTime(cutover.minusMillis(1).toEpochMilli());
            assertTrue(sessions.allows("system"));
            assertFalse(sessions.allows("fixture"));

            terminal.setCreateTime(cutover.toEpochMilli());
            assertFalse(sessions.allows("system"));
            terminal.setCreateTime(cutover.plusMillis(1).toEpochMilli());
            assertFalse(sessions.allows("system"));

            when(logic.getTerminalInfo()).thenReturn(null);
            assertFalse(sessions.allows("system"));
        }
    }

    @Test
    void legacyFallbackNeedsAnUnexpiredFiniteWindow() {
        Instant cutover = Instant.now().minusSeconds(120);
        AppSessionService sessions = new AppSessionService(apps, cutover.toString());
        terminal.setCreateTime(cutover.minusSeconds(1).toEpochMilli());
        when(apps.getEnabledScope("system")).thenReturn(SYSTEM);
        when(logic.getTerminalInfo()).thenReturn(terminal);
        SaTokenConfig config = new SaTokenConfig().setTimeout(60);
        when(logic.getConfigOrGlobal()).thenReturn(config);

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getStpLogic).thenReturn(logic);
            assertFalse(sessions.legacyWindowOpen());
            assertFalse(sessions.allows("system"));

            config.setTimeout(-1);
            assertFalse(sessions.legacyWindowOpen());
            assertFalse(sessions.allows("system"));
        }
    }

    @Test
    void newTokenUsesItsOwnAppAndRejectsStaleVersionEvenInLegacyWindow() {
        Instant cutover = Instant.now().minusSeconds(5);
        AppSessionService sessions = new AppSessionService(apps, cutover.toString());
        terminal.setCreateTime(cutover.minusSeconds(1).toEpochMilli());
        when(apps.getEnabledScope("system")).thenReturn(SYSTEM);
        when(apps.getEnabledScope("fixture")).thenReturn(SECOND);
        when(logic.getTerminalInfo()).thenReturn(terminal);
        when(logic.getConfigOrGlobal()).thenReturn(new SaTokenConfig().setTimeout(3600));

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getStpLogic).thenReturn(logic);
            sessions.login(10L, SECOND);
            ArgumentCaptor<SaLoginParameter> login =
                    ArgumentCaptor.forClass(SaLoginParameter.class);
            stp.verify(() -> StpUtil.login(eq(10L), login.capture()));
            terminal.setExtraData(login.getValue().getTerminalExtraData());
            assertTrue(sessions.allows("fixture"));
            assertFalse(sessions.allows("system"));

            when(apps.getEnabledScope("fixture")).thenReturn(new AppScopeDTO(2, "fixture", 2));
            assertFalse(sessions.allows("fixture"));
        }
    }
}
