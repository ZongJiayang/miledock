package com.miledock.bootstrap;

import cn.dev33.satoken.stp.StpUtil;
import java.net.URI;
import java.net.http.*;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.cache.CacheManager;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.ObjectMapper;
import static org.junit.jupiter.api.Assertions.*;

/** 通过真实 HTTP 请求验证管理员权限和用户生命周期，同时检查会话与缓存的 Redis 装配。 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class UserApiTest {
    @LocalServerPort int port;
    @Autowired ObjectMapper json;
    @Autowired CacheManager cacheManager;
    private final HttpClient client = HttpClient.newHttpClient();

    private HttpResponse<String> request(String method, String path, String token,
                                         Map<String, ?> body) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path));
        if (token != null) builder.header("miledock-token", token);
        if (body != null) builder.header("Content-Type", "application/json");
        builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
            : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test void userLifecycleAndSecurity() throws Exception {
        String users = "/api/v1/users";
        String absent = users + "/" + UUID.randomUUID();
        assertEquals(401, request("GET", absent, null, null).statusCode());
        String login = "/api/v1/auth/login";
        assertEquals(401, request("POST", login, null,
            Map.of("username", "admin", "password", "wrong")).statusCode());
        var session = request("POST", login, null,
            Map.of("username", "admin", "password", "test-only-password"));
        assertEquals(200, session.statusCode(), session.body());
        String token = json.readTree(session.body()).get("token").asString();
        assertEquals("admin", StpUtil.getLoginIdByToken(token));
        try {
            var body = Map.of("username", "u" + UUID.randomUUID().toString().substring(0, 8),
                              "displayName", "Alice");
            var created = request("POST", users, token, body);
            assertEquals(201, created.statusCode(), created.body());
            assertEquals("ENABLED", json.readTree(created.body()).get("status").asString());
            String path = created.headers().firstValue("Location").orElseThrow();
            var duplicate = request("POST", users, token, body);
            assertEquals(409, duplicate.statusCode());
            assertEquals("USERNAME_EXISTS", json.readTree(duplicate.body()).get("code").asString());
            assertEquals(400, request("POST", users, token,
                Map.of("username", "!", "displayName", "Alice")).statusCode());
            assertEquals(200, request("POST", path + "/disable", token, null).statusCode());
            var read = request("GET", path, token, null);
            assertEquals(200, read.statusCode());
            assertEquals("DISABLED", json.readTree(read.body()).get("status").asString());
            assertEquals(404, request("GET", absent, token, null).statusCode());
        } finally {
            assertEquals(204, request("POST", "/api/v1/auth/logout", token, null).statusCode());
        }
        assertEquals(401, request("GET", absent, token, null).statusCode());
    }

    @Test void authenticatedNonAdminIsForbidden() throws Exception {
        // 构造已登录但无管理员角色的身份，单独验证 403 分支。
        String token = StpUtil.createLoginSession("viewer");
        try {
            var response = request("GET", "/api/v1/users/" + UUID.randomUUID(), token, null);
            assertEquals(403, response.statusCode(), response.body());
            assertEquals("FORBIDDEN", json.readTree(response.body()).get("code").asString());
        } finally {
            StpUtil.logoutByTokenValue(token);
        }
    }

    @Test void businessRoleGrantsAndRevocationsApplyToExistingSession() throws Exception {
        String admin = StpUtil.createLoginSession("admin");
        String viewerId = "reader_" + UUID.randomUUID();
        String viewer = StpUtil.createLoginSession(viewerId);
        String roleCode = "TEST_" + UUID.randomUUID().toString().replace("-", "").toUpperCase();
        String roles = "/api/v1/roles";
        String role = roles + "/" + roleCode;
        String member = role + "/members/" + viewerId;
        String absent = "/api/v1/users/" + UUID.randomUUID();
        var readOnly = Map.of("permissions", java.util.List.of("user:read"));
        try {
            var list = request("GET", roles, admin, null);
            assertEquals(200, list.statusCode(), list.body());
            assertTrue(list.body().contains("SYSTEM"));
            assertTrue(list.body().contains("BUSINESS"));
            assertEquals(201, request("POST", roles, admin, Map.of("code", roleCode, "name", "审核员")).statusCode());
            assertEquals(409, request("POST", roles, admin, Map.of("code", roleCode, "name", "重复")).statusCode());
            assertEquals(204, request("PUT", role + "/permissions", admin, readOnly).statusCode());
            assertEquals(204, request("PUT", member, admin, null).statusCode());
            // 同一令牌读不存在的用户得到业务 404，证明已通过 user:read 检查。
            assertEquals(404, request("GET", absent, viewer, null).statusCode());
            assertEquals(403, request("POST", absent + "/disable", viewer, null).statusCode());
            assertEquals(403, request("GET", roles, viewer, null).statusCode());
            assertEquals(400, request("PUT", role + "/permissions", admin,
                Map.of("permissions", java.util.List.of("rbac:manage"))).statusCode());
            assertEquals(404, request("GET", absent, viewer, null).statusCode());
            assertEquals(403, request("PUT", roles + "/ADMIN/members/" + viewerId, admin, null).statusCode());
            assertEquals(403, request("PUT", roles + "/ADMIN/state", admin, Map.of("enabled", false)).statusCode());
            assertEquals(204, request("PUT", role + "/state", admin, Map.of("enabled", false)).statusCode());
            assertEquals(403, request("GET", absent, viewer, null).statusCode());
            assertEquals(204, request("PUT", role + "/state", admin, Map.of("enabled", true)).statusCode());
            assertEquals(404, request("GET", absent, viewer, null).statusCode());
            assertEquals(204, request("DELETE", member, admin, null).statusCode());
            assertEquals(403, request("GET", absent, viewer, null).statusCode());
        } finally {
            StpUtil.logoutByTokenValue(viewer);
            StpUtil.logoutByTokenValue(admin);
        }
    }

    @Test void usesRedisForSessionsAndApplicationCache() {
        assertInstanceOf(cn.dev33.satoken.dao.SaTokenDaoForRedisTemplate.class,
            cn.dev33.satoken.SaManager.getSaTokenDao());
        assertInstanceOf(RedisCacheManager.class, cacheManager);
        var cache = cacheManager.getCache("integration");
        String key = UUID.randomUUID().toString();
        try {
            cache.put(key, "value");
            assertEquals("value", cache.get(key, String.class));
        } finally {
            cache.evict(key);
        }
    }
}
