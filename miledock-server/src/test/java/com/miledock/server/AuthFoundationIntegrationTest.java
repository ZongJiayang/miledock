package com.miledock.server;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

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
import com.miledock.module.auth.enums.LoginIdentityType;
import com.miledock.module.auth.framework.AuthAppRoute;
import com.miledock.module.auth.framework.LoginChannelHttp;
import com.miledock.module.auth.service.account.AccountService;
import com.miledock.module.auth.service.account.LoginIdentityService;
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
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** 在独立 PostgreSQL schema 中验证并发开户及账号、应用状态流转。 */
@EnabledIfSystemProperty(named = "auth.integration", matches = "true")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(AuthFoundationIntegrationTest.FixtureRoutes.class)
class AuthFoundationIntegrationTest {
    private static final String VERIFY_SERVICE_TOKEN = UUID.randomUUID().toString();
    @Autowired private AccountApi accounts;
    @Autowired private AccountService accountService;
    @Autowired private PasswordAccountService passwords;
    @Autowired private AppService apps;
    @Autowired private AppSessionService sessions;
    @Autowired private LoginIdentityService identities;
    @MockitoBean private LoginChannelHttp channelHttp;
    @LocalServerPort private int port;
    private final HttpClient client = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();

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
        registry.add("miledock.auth.verify-service-token", () -> VERIFY_SERVICE_TOKEN);
        registry.add("miledock.auth.channels.otp.delivery-url", () -> "https://delivery.example.test/send");
        registry.add("miledock.auth.channels.otp.delivery-token", () -> "test-delivery-token");
        registry.add("miledock.auth.channels.otp.digest-key", () -> VERIFY_SERVICE_TOKEN);
        registry.add("miledock.auth.channels.lark.client-id", () -> "test-lark");
        registry.add("miledock.auth.channels.lark.client-secret", () -> "test-lark-secret");
        registry.add("miledock.auth.channels.lark.redirect-uri", () -> "https://app.example.test/lark");
        registry.add("miledock.auth.channels.tuji.client-id", () -> "test-tuji");
        registry.add("miledock.auth.channels.tuji.client-secret", () -> "test-tuji-secret");
        registry.add("miledock.auth.channels.tuji.redirect-uri", () -> "https://app.example.test/tuji");
        registry.add("miledock.auth.channels.tuji.token-url", () -> "https://tuji.example.test/token");
        registry.add("miledock.auth.channels.tuji.authorization-url",
                () -> "https://tuji.example.test/authorize?clientId={clientId}&redirectUri={redirectUri}&state={state}");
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

    @Test
    void passwordLoginAndTokenVerificationRespectApplicationAndIdentity() throws Exception {
        SubjectKeyDTO key = new SubjectKeyDTO("USER", "DEFAULT", "PLATFORM_USER", "9137");
        AccountSubjectDTO enrolled = accounts.openSubject(key, null);
        String username = "member-" + UUID.randomUUID();
        String password = UUID.randomUUID().toString();
        passwords.grantUsername(key, username);
        passwords.replacePassword(enrolled.accountId(), password);
        long peer = apps.create(new AppCreateReqVO("peer", "对端应用", null));
        apps.updateStatus(new AppStatusReqVO(peer, CommonStatusEnum.ENABLED));

        authRequest(401, "login", null, Map.of("username", username, "password", "incorrect"));
        authRequest(403, "login", null, Map.of("username", username, "password", password, "policyCode", "missing"));
        JsonNode session = authRequest(200, "login", null, Map.of("username", username, "password", password));
        String token = session.path("token").asString();
        assertFalse(token.isBlank());
        assertTrue(session.path("expiresIn").asLong() > 0);

        authRequest(403, "/open-api/auth/verify-token", token, null, Map.of("appCode", "system"));
        authRequest(403, "/open-api/auth/verify-token", token, "invalid-service-token", Map.of("appCode", "system"));
        verifyToken(401, null, "system");
        verifyToken(401, UUID.randomUUID().toString(), "system");
        verifyToken(403, token, "peer");
        JsonNode verified = verifyToken(200, token, "system");
        assertEquals("system", verified.path("appCode").asString());
        assertEquals(enrolled.accountId(), verified.path("accountId").asLong());
        assertEquals(enrolled.accountSubjectId(), verified.path("accountSubjectId").asLong());
        assertEquals(key.subjectId(), verified.path("subjectId").asString());
        assertFalse(verified.has("token"));

        accounts.closeSubject(key);
        verifyToken(403, token, "system");
        accounts.openSubject(key, null);
        verifyToken(403, token, "system");
        authRequest(401, "login", null, Map.of("username", username, "password", "incorrect"));
        authRequest(401, "login", null, Map.of("username", username, "password", "incorrect"));
        authRequest(429, "login", null, Map.of("username", username, "password", "incorrect"));
    }

    private JsonNode authRequest(int expected, String path, String token, Map<String, String> payload) throws Exception {
        return authRequest(expected, "/client-api/auth/" + path, token, null, payload);
    }

    @Test
    void otpAndProviderChallengesOnlyAuthenticateVerifiedBindingsOnce() throws Exception {
        SubjectKeyDTO key = new SubjectKeyDTO("USER", "DEFAULT", "PLATFORM_USER", "9138");
        AccountSubjectDTO enrolled = accounts.openSubject(key, null);
        String email = UUID.randomUUID() + "@example.test";
        identities.grantVerified(key, LoginIdentityType.EMAIL, "GLOBAL", email);
        identities.grantVerified(key, LoginIdentityType.OPEN_ID, "LARK:test-lark", "lark-user");
        identities.grantVerified(key, LoginIdentityType.OPEN_ID, "TUJI:test-tuji", "tuji-user");

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer providers = MockRestServiceServer.bindTo(builder).build();
        when(channelHttp.client()).thenReturn(builder.build());
        AtomicReference<String> sentCode = new AtomicReference<>();
        providers.expect(requestTo("https://delivery.example.test/send"))
                .andExpect(header("Authorization", "Bearer test-delivery-token"))
                .andExpect(request -> {
                    JsonNode body = json.readTree(((MockClientHttpRequest) request).getBodyAsString());
                    assertEquals(email, body.path("recipient").asString());
                    sentCode.set(body.path("code").asString());
                }).andRespond(withSuccess());
        providers.expect(requestTo("https://open.feishu.cn/open-apis/authen/v2/oauth/token"))
                .andExpect(jsonPath("$.code_verifier").isNotEmpty())
                .andRespond(withSuccess("{\"code\":0,\"access_token\":\"test-lark-user-token\"}", MediaType.APPLICATION_JSON));
        providers.expect(requestTo("https://open.feishu.cn/open-apis/authen/v1/user_info"))
                .andExpect(header("Authorization", "Bearer test-lark-user-token"))
                .andRespond(withSuccess("{\"code\":0,\"data\":{\"open_id\":\"lark-user\"}}", MediaType.APPLICATION_JSON));
        providers.expect(requestTo("https://tuji.example.test/token"))
                .andExpect(jsonPath("$.redirectUri").value("https://app.example.test/tuji"))
                .andRespond(withSuccess("{\"succ\":true,\"data\":{\"outerUser\":{\"userId\":\"tuji-user\"}}}", MediaType.APPLICATION_JSON));

        JsonNode otp = authRequest(200, "login/challenge", null,
                Map.of("policyCode", "otp", "identityType", "EMAIL", "identifier", email));
        Map<String, String> otpLogin = Map.of("policyCode", "otp", "identityType", "EMAIL", "identifier", email,
                "challengeId", otp.path("challengeId").asString(), "verificationCode", sentCode.get());
        Map<String, String> wrongCode = new HashMap<>(otpLogin);
        wrongCode.put("verificationCode", "000000".equals(sentCode.get()) ? "111111" : "000000");
        authRequest(401, "login", null, wrongCode);
        assertLoginAccount(enrolled, authRequest(200, "login", null, otpLogin));
        authRequest(401, "login", null, otpLogin);

        for (String policy : List.of("lark", "tuji")) {
            JsonNode challenge = authRequest(200, "login/challenge", null, Map.of("policyCode", policy));
            assertTrue(challenge.path("authorizationUrl").asString().contains(challenge.path("state").asString()));
            Map<String, String> login = Map.of("policyCode", policy,
                    "challengeId", challenge.path("challengeId").asString(),
                    "state", challenge.path("state").asString(), "authorizationCode", "fixture-authorization-code");
            Map<String, String> wrongState = new HashMap<>(login);
            wrongState.put("state", "A".repeat(43));
            authRequest(401, "login", null, wrongState);
            assertLoginAccount(enrolled, authRequest(200, "login", null, login));
            authRequest(401, "login", null, login);
        }
        providers.verify();
    }

    private void assertLoginAccount(AccountSubjectDTO enrolled, JsonNode login) throws Exception {
        JsonNode verified = verifyToken(200, login.path("token").asString(), "system");
        assertEquals(enrolled.accountId(), verified.path("accountId").asLong());
        assertEquals(enrolled.accountSubjectId(), verified.path("accountSubjectId").asLong());
    }

    private JsonNode verifyToken(int expected, String token, String appCode) throws Exception {
        return authRequest(expected, "/open-api/auth/verify-token", token, VERIFY_SERVICE_TOKEN, Map.of("appCode", appCode));
    }

    private JsonNode authRequest(int expected, String path, String token, String serviceToken,
                                 Map<String, String> payload) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(payload)));
        if (token != null) {
            request.header("miledock-token", token);
        }
        if (serviceToken != null) {
            request.header("miledock-service-token", serviceToken);
        }
        HttpResponse<String> response = client.send(request.build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(expected, response.statusCode(), path);
        return json.readTree(response.body()).path("data");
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

        @Bean
        AuthAppRoute peerRoute() {
            return new AuthAppRoute("peer", List.of("/client-api/peer/**"));
        }
    }
}
