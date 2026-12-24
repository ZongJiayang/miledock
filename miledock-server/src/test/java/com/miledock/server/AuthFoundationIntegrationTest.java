package com.miledock.server;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import cn.dev33.satoken.session.SaTerminalInfo;
import cn.dev33.satoken.stp.StpLogic;
import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.stp.parameter.SaLoginParameter;
import com.miledock.framework.common.enums.CommonStatusEnum;
import com.miledock.module.auth.api.account.AccountApi;
import com.miledock.module.auth.api.account.dto.AccountSubjectDTO;
import com.miledock.module.auth.api.account.dto.SubjectKeyDTO;
import com.miledock.module.auth.controller.admin.app.vo.AppCreateReqVO;
import com.miledock.module.auth.controller.admin.app.vo.AppStatusReqVO;
import com.miledock.module.auth.enums.AccountSecurityStatus;
import com.miledock.module.auth.framework.AuthAppRoute;
import com.miledock.module.auth.service.account.AccountService;
import com.miledock.module.auth.service.account.PasswordAccountService;
import com.miledock.module.auth.service.app.AppService;
import com.miledock.module.auth.service.auth.AppSessionService;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/** 在独立 PostgreSQL schema 中验证并发开户及账号、应用状态流转。 */
@EnabledIfSystemProperty(named = "auth.integration", matches = "true")
@SpringBootTest
@Import(AuthFoundationIntegrationTest.FixtureRoutes.class)
class AuthFoundationIntegrationTest {
    @Autowired private AccountApi accounts;
    @Autowired private AccountService accountService;
    @Autowired private PasswordAccountService passwords;
    @Autowired private AppService apps;
    @Autowired private AppSessionService sessions;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) throws Exception {
        String schema = "auth_test_" + UUID.randomUUID().toString().replace("-", "");
        String url = System.getenv().getOrDefault(
                "AUTH_TEST_DB_URL", "jdbc:postgresql://127.0.0.1:55472/miledock_test");
        String user = System.getenv().getOrDefault("TEST_DB_USER", "postgres");
        String pass = System.getenv().getOrDefault("TEST_DB_PASSWORD", "");
        try (Connection connection = DriverManager.getConnection(url, user, pass);
                Statement statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA " + schema);
            connection.setSchema(schema);
            String ddl = Files.readString(Path.of("../sql/miledock_auth_schema.sql"));
            statement.execute(ddl);
            statement.execute(ddl);
        }
        registry.add("spring.datasource.url", () -> url + (url.contains("?") ? "&" : "?") + "currentSchema=" + schema);
        registry.add("spring.datasource.username", () -> user);
        registry.add("spring.datasource.password", () -> pass);
        registry.add("spring.data.redis.host", () -> "127.0.0.1");
        registry.add("spring.data.redis.password", () -> "");
    }

    @Test
    void concurrentOpenReturnsOneAccountAndUnbindNeverReusesCancelledAccount() throws Exception {
        SubjectKeyDTO first = new SubjectKeyDTO("TEST", "DEFAULT", "USER", "first");
        SubjectKeyDTO second = new SubjectKeyDTO("TEST", "DEFAULT", "USER", "second");
        AccountSubjectDTO opened;
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<AccountSubjectDTO> left = executor.submit(() -> {
                start.await();
                return accounts.openSubject(first, null);
            });
            Future<AccountSubjectDTO> right = executor.submit(() -> {
                start.await();
                return accounts.openSubject(first, null);
            });
            start.countDown();
            opened = left.get(10, TimeUnit.SECONDS);
            assertEquals(opened, right.get(10, TimeUnit.SECONDS));
        }

        String password = UUID.randomUUID().toString();
        passwords.grantUsername(first, "AuthMember");
        passwords.replacePassword(opened.accountId(), password);
        AccountSubjectDTO firstLogin = passwords.authenticate(first, "AuthMember", password);
        assertNotNull(firstLogin);
        assertFalse(valid(opened));

        assertEquals(opened.accountId(), accounts.openSubject(second, opened.accountId()).accountId());
        assertNull(passwords.authenticate(second, "AuthMember", password));
        passwords.grantUsername(second, "AuthMember");
        AccountSubjectDTO secondLogin = passwords.authenticate(second, "AuthMember", password);
        assertNotNull(secondLogin);

        accounts.closeSubject(first);
        assertFalse(valid(firstLogin));
        assertTrue(valid(secondLogin));
        assertNull(passwords.authenticate(first, "AuthMember", password));
        assertEquals(opened.accountId(), accounts.openSubject(first, null).accountId());
        assertFalse(valid(firstLogin));

        accountService.updateSecurity(opened.accountId(), AccountSecurityStatus.FROZEN, null);
        assertFalse(valid(secondLogin));
        assertNull(passwords.authenticate(second, "AuthMember", password));
        accountService.updateSecurity(opened.accountId(), AccountSecurityStatus.NORMAL, null);
        assertFalse(valid(secondLogin));
        AccountSubjectDTO afterUnfreeze = passwords.authenticate(second, "AuthMember", password);
        assertNotNull(afterUnfreeze);

        accounts.unbindSubject(first);
        assertTrue(valid(afterUnfreeze));
        accounts.unbindSubject(second);
        assertFalse(valid(afterUnfreeze));
        AccountSubjectDTO reopened = accounts.openSubject(first, opened.accountId());
        assertNotEquals(opened.accountId(), reopened.accountId());
        passwords.grantUsername(first, "AuthMember");
        assertNull(passwords.authenticate(first, "AuthMember", password));
    }

    @Test
    void stopsAndReenablesUsingANewApplicationVersion() {
        assertNotNull(apps.getEnabledScope("system"));
        long id = apps.create(new AppCreateReqVO("fixture", "测试应用", "说明"));
        assertNull(apps.getEnabledScope("fixture"));
        apps.updateStatus(new AppStatusReqVO(id, CommonStatusEnum.ENABLED));
        long oldVersion = apps.getEnabledScope("fixture").sessionVersion();
        StpLogic logic = mock(StpLogic.class);
        SaTerminalInfo terminal = new SaTerminalInfo();
        when(logic.getTerminalInfo()).thenReturn(terminal);
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getStpLogic).thenReturn(logic);
            sessions.login(18L, apps.getEnabledScope("fixture"));
            ArgumentCaptor<SaLoginParameter> login = ArgumentCaptor.forClass(SaLoginParameter.class);
            stp.verify(() -> StpUtil.login(eq(18L), login.capture()));
            terminal.setExtraData(login.getValue().getTerminalExtraData());
            assertTrue(sessions.allows("fixture"));
            assertFalse(sessions.allows("system"));

            apps.updateStatus(new AppStatusReqVO(id, CommonStatusEnum.DISABLED));
            apps.updateStatus(new AppStatusReqVO(id, CommonStatusEnum.DISABLED));
            assertFalse(sessions.allows("fixture"));
            apps.updateStatus(new AppStatusReqVO(id, CommonStatusEnum.ENABLED));
            assertEquals(oldVersion + 1, apps.getEnabledScope("fixture").sessionVersion());
            assertFalse(sessions.allows("fixture"));
        }
    }

    private boolean valid(AccountSubjectDTO session) {
        return accounts.allowsSession(session.accountSubjectId(), session.accountSessionVersion(),
                session.subjectSessionVersion());
    }

    /** 登记应用专用路径以验证应用启用规则。 */
    @TestConfiguration
    static class FixtureRoutes {
        @Bean
        AuthAppRoute fixtureRoute() {
            return new AuthAppRoute("fixture", List.of("/client-api/fixture/**"));
        }
    }
}
