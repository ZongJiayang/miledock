package com.miledock.bootstrap;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.ObjectMapper;
import static org.junit.jupiter.api.Assertions.*;

/** 通过真实 HTTP、PostgreSQL 和 Redis 验证平台账号生命周期及与后台的隔离。 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class AccountApiTest {
    private static final String ACCOUNTS = "/platform/v1/accounts";
    private static final String SESSIONS = "/platform/v1/sessions";
    private static final String ME = "/platform/v1/me";
    private static final String CSRF = "X-CSRF-Token";
    private static final String PASSWORD = "test-account-password";

    @LocalServerPort int port;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    private final HttpClient client = HttpClient.newHttpClient();
    private final List<UUID> created = new ArrayList<>();

    // 请求在服务器线程中提交，测试线程的事务无法回滚这些写入。
    @AfterEach void removeAccounts() {
        for (UUID id : created) {
            db.update("DELETE FROM md_account WHERE id = ?", id);
        }
    }

    private HttpResponse<String> request(int status, String method, String path, Map<String, ?> body,
                                         String... headers) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path));
        if (headers.length > 0) builder.headers(headers);
        if (body != null) builder.header("Content-Type", "application/json");
        builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
            : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
        var response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(status, response.statusCode(), () -> method + " " + path + " " + response.body());
        return response;
    }

    private String register(String username) throws Exception {
        var body = Map.of("username", username, "password", PASSWORD, "displayName", "小林");
        var profile = json.readTree(request(201, "POST", ACCOUNTS, body).body());
        String id = profile.get("id").asString();
        created.add(UUID.fromString(id));
        assertEquals(username.toLowerCase(Locale.ROOT), profile.get("username").asString());
        assertEquals("小林", profile.get("displayName").asString());
        assertEquals(3, profile.size(), "注册响应只返回资料，不返回凭据");
        return id;
    }

    private record Session(String cookie, String csrf) {
        String[] headers() { return new String[]{"Cookie", cookie, CSRF, csrf}; }
    }

    private Session login(String username, String id) throws Exception {
        var login = request(200, "POST", SESSIONS, Map.of("username", username, "password", PASSWORD));
        var profile = json.readTree(login.body());
        assertEquals(id, profile.get("id").asString());
        assertEquals(3, profile.size(), "登录响应只返回资料，不返回凭据");
        String cookie = login.headers().firstValue("Set-Cookie").orElseThrow();
        assertTrue(cookie.startsWith("miledock-session="));
        assertTrue(cookie.contains("HttpOnly"));
        assertTrue(cookie.contains("SameSite=Lax"));
        assertTrue(cookie.contains("Path=/platform/v1"));
        assertTrue(cookie.contains("Max-Age=28800"));
        assertEquals("no-store", login.headers().firstValue("Cache-Control").orElseThrow());
        return new Session(cookie.split(";", 2)[0], login.headers().firstValue(CSRF).orElseThrow());
    }

    @Test void registrationAndLoginValidateCredentialsAndOrigin() throws Exception {
        String name = "User_" + UUID.randomUUID().toString().substring(0, 8);
        request(400, "POST", ACCOUNTS, Map.of("username", name, "password", "short", "displayName", "小林"));
        String id = register(name);
        String lower = name.toLowerCase(Locale.ROOT);
        // 注册先写账号再写凭证，后一步冲突时不得留下没有凭证的账号。
        String duplicate = "同名" + UUID.randomUUID();
        request(409, "POST", ACCOUNTS, Map.of("username", lower, "password", PASSWORD, "displayName", duplicate));
        assertEquals(0, db.queryForObject("SELECT count(*) FROM md_account WHERE display_name = ?", Integer.class, duplicate));
        request(401, "POST", SESSIONS, Map.of("username", name, "password", "wrong-long-password"));
        request(403, "POST", SESSIONS, Map.of("username", name, "password", PASSWORD), "Origin", "https://other.example");
        var session = login(lower, id);
        request(204, "DELETE", SESSIONS + "/current", null, session.headers());
    }

    @Test void disabledAccountAndRotatedVersionBlockExistingSessions() throws Exception {
        String username = "state_" + UUID.randomUUID().toString().substring(0, 8);
        String id = register(username);
        UUID key = UUID.fromString(id);
        String hash = db.queryForObject("SELECT password_hash FROM md_account_identity WHERE account_id = ?", String.class, key);
        assertTrue(hash.startsWith("$argon2id$"));
        var session = login(username, id);
        try {
            db.update("UPDATE md_account SET status = 'DISABLED' WHERE id = ?", key);
            request(401, "GET", ME, null, session.headers());
            request(401, "POST", SESSIONS, Map.of("username", username, "password", PASSWORD));
            // 重新启用并提高会话版本时，旧设备必须重新登录才能读写。
            db.update("UPDATE md_account SET status = 'ACTIVE', session_version = session_version + 1 WHERE id = ?", key);
            request(401, "PATCH", ME, Map.of("displayName", "失效会话"), session.headers());
            var fresh = login(username, id);
            request(204, "DELETE", SESSIONS + "/current", null, fresh.headers());
        } finally {
            request(204, "DELETE", SESSIONS + "/current", null, session.headers());
        }
    }

    @Test void profileIsBoundToAuthenticatedAccountAndWritesRequireItsCsrfToken() throws Exception {
        String a = "a_" + UUID.randomUUID().toString().substring(0, 8);
        String b = "b_" + UUID.randomUUID().toString().substring(0, 8);
        String idA = register(a);
        String idB = register(b);
        var alice = login(a, idA);
        var bob = login(b, idB);
        try {
            var patch = Map.of("displayName", "新名字");
            request(403, "PATCH", ME, patch, "Cookie", alice.cookie());
            request(403, "PATCH", ME, patch, "Cookie", alice.cookie(), CSRF, bob.csrf());
            request(403, "PATCH", ME, patch, "Cookie", alice.cookie(), CSRF, alice.csrf(), "Origin", "https://other.example");
            request(400, "PATCH", ME, Map.of("displayName", "  "), alice.headers());
            var before = request(200, "GET", ME, null, "Cookie", alice.cookie());
            assertEquals("小林", json.readTree(before.body()).get("displayName").asString());
            // 刷新页面后从 /me 重新取得令牌，查询参数不能改变修改目标。
            String csrf = before.headers().firstValue(CSRF).orElseThrow();
            var updated = request(200, "PATCH", ME + "?id=" + idB, patch, "Cookie", alice.cookie(), CSRF, csrf);
            assertEquals(idA, json.readTree(updated.body()).get("id").asString());
            var mine = json.readTree(request(200, "GET", ME, null, alice.headers()).body());
            assertEquals("新名字", mine.get("displayName").asString());
            var other = json.readTree(request(200, "GET", ME, null, bob.headers()).body());
            assertEquals(idB, other.get("id").asString());
            assertEquals("小林", other.get("displayName").asString());
        } finally {
            request(204, "DELETE", SESSIONS + "/current", null, alice.headers());
            request(204, "DELETE", SESSIONS + "/current", null, bob.headers());
        }
    }

    @Test void logoutRevokesOnlyCurrentSessionAndAdminCredentialsAreNotInterchangeable() throws Exception {
        request(401, "GET", ME, null);
        String name = "u_" + UUID.randomUUID().toString().substring(0, 8);
        String id = register(name);
        var phone = login(name, id);
        var desktop = login(name, id);
        var login = request(200, "POST", "/api/v1/auth/login", Map.of("username", "admin", "password", "test-only-password"));
        String admin = json.readTree(login.body()).get("token").asString();
        try {
            request(401, "GET", ME, null, "miledock-token", admin);
            request(401, "GET", ME, null, "Cookie", "miledock-session=" + admin);
            String userToken = phone.cookie().split("=", 2)[1];
            request(401, "GET", "/api/v1/users/" + id, null, "Cookie", phone.cookie(), "miledock-token", userToken);
            request(403, "DELETE", SESSIONS + "/current", null, "Cookie", phone.cookie(), CSRF, desktop.csrf());
            request(204, "DELETE", SESSIONS + "/current", null, phone.headers());
            request(401, "GET", ME, null, phone.headers());
            request(200, "GET", ME, null, desktop.headers());
        } finally {
            request(204, "POST", "/api/v1/auth/logout", null, "miledock-token", admin);
            request(204, "DELETE", SESSIONS + "/current", null, desktop.headers());
        }
    }
}
