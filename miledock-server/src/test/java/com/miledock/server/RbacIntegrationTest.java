package com.miledock.server;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.*;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.sql.DriverManager;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 真实 HTTP、独立数据库与 Redis 集成验收，每次使用全新 schema。 */
@EnabledIfSystemProperty(named = "integration", matches = "true")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class RbacIntegrationTest {
    private static final String RUN = UUID.randomUUID().toString().replace("-", "");
    private static final String PASSWORD = UUID.randomUUID().toString();
    private static final String NAME = "member" + RUN;
    private static final String ADMIN = "root" + RUN;
    private static final String AUTH = "/client-api/auth/",
            SYS = "/admin-api/system/",
            PROFILE = "/client-api/user/profile/";
    private final JdbcTemplate db;
    private final StringRedisTemplate redis;
    private final JsonMapper json = JsonMapper.builder().build();
    private final HttpClient client = HttpClient.newHttpClient();
    private String root, token;
    private long uid, reader, auditor, query, logs;
    @LocalServerPort int port;

    @Autowired
    RbacIntegrationTest(JdbcTemplate db, StringRedisTemplate redis) {
        this.db = db;
        this.redis = redis;
    }

    @DynamicPropertySource
    static void setup(DynamicPropertyRegistry props) throws Exception {
        String schema = "test_" + RUN;
        String url =
                "jdbc:postgresql://127.0.0.1:"
                        + Integer.parseInt(System.getenv().getOrDefault("TEST_PG_PORT", "55472"))
                        + "/miledock_test";
        String user = System.getenv().getOrDefault("TEST_DB_USER", "postgres");
        String pass = System.getenv().getOrDefault("TEST_DB_PASSWORD", "");
        try (var connection = DriverManager.getConnection(url, user, pass);
                var sql = connection.createStatement()) {
            sql.execute("CREATE SCHEMA " + schema);
            connection.setSchema(schema);
            for (int i = 0; i < 2; i++) {
                sql.execute(Files.readString(Path.of("../sql/schema.sql")));
                sql.execute(Files.readString(Path.of("../sql/data.sql")));
            }
        }
        props.add("spring.datasource.url", () -> url + "?currentSchema=" + schema);
        props.add("spring.datasource.username", () -> user);
        props.add("spring.datasource.password", () -> pass);
        props.add("spring.data.redis.host", () -> "127.0.0.1");
        props.add(
                "spring.data.redis.port",
                () -> Integer.parseInt(System.getenv().getOrDefault("TEST_REDIS_PORT", "56382")));
        props.add("spring.data.redis.database", () -> 14);
        props.add("miledock.bootstrap.username", () -> ADMIN);
        props.add("miledock.bootstrap.password", () -> PASSWORD);
    }

    private JsonNode call(int expected, String method, String path, String auth, Object data)
            throws Exception {
        var req =
                HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                        .timeout(Duration.ofSeconds(15))
                        .header("Content-Type", "application/json");
        if (auth != null) req.header("miledock-token", auth);
        var res =
                client.send(
                        req.method(
                                        method,
                                        data == null
                                                ? HttpRequest.BodyPublishers.noBody()
                                                : HttpRequest.BodyPublishers.ofString(
                                                        json.writeValueAsString(data)))
                                .build(),
                        HttpResponse.BodyHandlers.ofString());
        assertEquals(
                expected, res.statusCode(), path + " " + res.headers().firstValue("X-Trace-Id"));
        assertTrue(res.headers().firstValue("X-Trace-Id").isPresent());
        var body = json.readTree(res.body());
        if (expected == 200) assertEquals(0, body.path("code").asInt());
        return body.path("data");
    }

    private JsonNode get(String path, String auth) throws Exception {
        return call(200, "GET", path, auth, null);
    }

    private JsonNode post(String path, Object data) throws Exception {
        return call(200, "POST", SYS + path, root, data);
    }

    private String login(String name) throws Exception {
        return call(
                        200,
                        "POST",
                        AUTH + "login",
                        null,
                        Map.of("username", name, "password", PASSWORD))
                .path("token")
                .asString();
    }

    private void assign(long role, Long... ids) throws Exception {
        post("permission/assign-role-menu", Map.of("roleId", role, "menuIds", ids));
    }

    private void roles(Long... ids) throws Exception {
        post("permission/assign-user-role", Map.of("userId", uid, "roleIds", ids));
    }

    private long createRole(String code) throws Exception {
        return post(
                        "role/create",
                        Map.of("name", code, "code", code, "sort", 0, "status", "ENABLED"))
                .asLong();
    }

    private void status(String resource, long id, String state) throws Exception {
        call(
                200,
                "PUT",
                SYS + resource + "/update-status",
                root,
                Map.of("id", id, "status", state));
    }

    @Test
    @Order(1)
    void repeatableSeedAndBootstrap() throws Exception {
        assertEquals(3, db.queryForObject("select count(*) from sys_role", Integer.class));
        assertEquals(28, db.queryForObject("select count(*) from sys_menu", Integer.class));
        root = login(ADMIN);
        assertTrue(get(SYS + "user/page", root).path("total").asLong() > 0);
        assertEquals(6, get(AUTH + "get-menu-tree", root).get(0).path("children").size());
    }

    @Test
    @Order(2)
    void registerAndRejectDuplicates() throws Exception {
        var req = Map.of("username", NAME, "password", PASSWORD, "nickname", "成员");
        uid = call(200, "POST", AUTH + "register", null, req).asLong();
        call(400, "POST", AUTH + "register", null, req);
        call(
                400,
                "POST",
                AUTH + "register",
                null,
                Map.of(
                        "username",
                        "forged",
                        "password",
                        PASSWORD,
                        "nickname",
                        "伪造",
                        "roleIds",
                        List.of(1)));
        assertEquals(
                0,
                db.queryForObject(
                        "select count(*) from sys_account where credential=? OR credential NOT LIKE"
                                + " 'pbkdf2-sha256$%'",
                        Integer.class, PASSWORD));
    }

    @Test
    @Order(3)
    void loginSessionAndIsolation() throws Exception {
        call(401, "GET", AUTH + "get-user-info", null, null);
        call(400, "POST", AUTH + "login", null, Map.of("username", NAME, "password", "wrong"));
        token = login(NAME);
        assertTrue(Boolean.TRUE.equals(redis.hasKey("miledock-token:login:token:" + token)));
        assertEquals(
                "user", get(AUTH + "get-permission-info", token).path("roles").get(0).asString());
        call(403, "GET", SYS + "user/page", token, null);
        call(
                400,
                "PUT",
                PROFILE + "update",
                token,
                Map.of(
                        "userId",
                        get(AUTH + "get-user-info", root).path("id").asLong(),
                        "nickname",
                        "越权"));
        call(200, "PUT", PROFILE + "update", token, Map.of("nickname", "本人"));
        assertEquals("本人", get(PROFILE + "get", token).path("nickname").asString());
        assertEquals("超级管理员", get(PROFILE + "get", root).path("nickname").asString());
    }

    @Test
    @Order(4)
    void permissionsUnionAndImmediateRevocation() throws Exception {
        reader = createRole("reader");
        auditor = createRole("auditor");
        query =
                db.queryForObject(
                        "select id from sys_menu where permission='system:user:query'", Long.class);
        logs =
                db.queryForObject(
                        "select id from sys_menu where permission='system:login-log:query'",
                        Long.class);
        roles(reader, reader, auditor);
        assertEquals(2, get(SYS + "permission/list-user-roles?userId=" + uid, root).size());
        call(403, "GET", SYS + "user/page", token, null);
        assign(reader, query, query);
        assign(auditor, logs);
        get(SYS + "user/page", token);
        get(SYS + "login-log/page", token);
        assign(reader);
        call(403, "GET", SYS + "user/page", token, null);
        get(SYS + "login-log/page", token);
        status("role", auditor, "DISABLED");
        call(403, "GET", SYS + "login-log/page", token, null);
        assign(reader, query);
        long parent =
                db.queryForObject("select parent_id from sys_menu where id=?", Long.class, query);
        status("menu", parent, "DISABLED");
        call(403, "GET", SYS + "user/page", token, null);
        status("menu", parent, "ENABLED");
        get(SYS + "user/page", token);
        roles();
        call(403, "GET", SYS + "user/page", token, null);
    }

    @Test
    @Order(5)
    void protectAdminAndPreventPrivilegeEscalation() throws Exception {
        long rootId = get(AUTH + "get-user-info", root).path("id").asLong();
        call(
                400,
                "PUT",
                SYS + "user/update-status",
                root,
                Map.of("id", rootId, "status", "DISABLED"));
        call(
                400,
                "POST",
                SYS + "permission/assign-user-role",
                root,
                Map.of("userId", rootId, "roleIds", List.of()));
        long grant =
                db.queryForObject(
                        "select id from sys_menu where"
                                + " permission='system:permission:assign-user-role'",
                        Long.class);
        assign(reader, grant);
        roles(reader);
        call(
                403,
                "POST",
                SYS + "permission/assign-user-role",
                token,
                Map.of("userId", uid, "roleIds", List.of(1)));
    }

    @Test
    @Order(6)
    void logoutDisableAndReset() throws Exception {
        call(200, "POST", AUTH + "logout", token, null);
        call(401, "GET", PROFILE + "get", token, null);
        token = login(NAME);
        status("user", uid, "DISABLED");
        call(401, "GET", PROFILE + "get", token, null);
        call(400, "POST", AUTH + "login", null, Map.of("username", NAME, "password", PASSWORD));
        status("user", uid, "ENABLED");
        token = login(NAME);
        call(
                200,
                "PUT",
                SYS + "user/reset-password",
                root,
                Map.of("id", uid, "password", UUID.randomUUID().toString()));
        call(401, "GET", PROFILE + "get", token, null);
        assertTrue(get(SYS + "operation-log/page", root).path("total").asLong() > 0);
        assertTrue(
                db.queryForObject(
                                "select count(*) from sys_login_log where not success", Long.class)
                        >= 2);
    }

    @Test
    @Order(7)
    void rateLimit() throws Exception {
        for (int i = 1; i <= 6; i++)
            call(400, "POST", AUTH + "login", null, Map.of("username", NAME, "password", "wrong"));
        assertEquals(
                "超过限制",
                db.queryForObject(
                        "select reason from sys_login_log order by id desc limit 1", String.class));
    }

    private Map<String, Object> menu(long parent, String type) {
        var data = new HashMap<String, Object>();
        data.put("parentId", parent);
        data.put("name", "新建节点");
        data.put("sort", 42);
        data.put("visible", true);
        data.put("keepAlive", false);
        data.put("status", "ENABLED");
        data.put("type", type);
        return data;
    }

    @Test
    @Order(8)
    void treeValidationAndCleanup() throws Exception {
        long parent = post("menu/create", menu(0, "DIRECTORY")).asLong();
        long child = post("menu/create", menu(parent, "MENU")).asLong();
        var button = menu(child, "BUTTON");
        button.put("permission", "system:example:query");
        long node = post("menu/create", button).asLong();
        assign(reader, node);
        var cycle = menu(child, "DIRECTORY");
        cycle.put("id", parent);
        call(400, "PUT", SYS + "menu/update", root, cycle);
        cycle.put("parentId", parent);
        call(400, "PUT", SYS + "menu/update", root, cycle);
        call(400, "POST", SYS + "menu/create", root, menu(node, "MENU"));
        call(400, "DELETE", SYS + "menu/delete?id=" + parent, root, null);
        call(200, "DELETE", SYS + "menu/delete?id=" + node, root, null);
        assertTrue(get(SYS + "permission/list-role-menus?roleId=" + reader, root).isEmpty());
        call(200, "DELETE", SYS + "menu/delete?id=" + child, root, null);
        call(200, "DELETE", SYS + "menu/delete?id=" + parent, root, null);
        call(404, "GET", SYS + "menu/get?id=" + node, root, null);
    }

    @Test
    @Order(9)
    void profilePasswordAndDelete() throws Exception {
        String name = "second" + RUN;
        long id =
                post(
                                "user/create",
                                Map.of("username", name, "password", PASSWORD, "nickname", "第二名"))
                        .asLong();
        String session = login(name);
        String newPass = UUID.randomUUID().toString();
        call(
                400,
                "PUT",
                PROFILE + "update-password",
                session,
                Map.of("oldPassword", "bad", "newPassword", newPass));
        call(
                200,
                "PUT",
                PROFILE + "update-password",
                session,
                Map.of("oldPassword", PASSWORD, "newPassword", newPass));
        call(401, "GET", PROFILE + "get", session, null);
        session =
                call(
                                200,
                                "POST",
                                AUTH + "login",
                                null,
                                Map.of("username", name, "password", newPass))
                        .path("token")
                        .asString();
        post("permission/assign-user-role", Map.of("userId", id, "roleIds", List.of(reader)));
        call(200, "DELETE", SYS + "user/delete?id=" + id, root, null);
        call(401, "GET", PROFILE + "get", session, null);
        assertEquals(
                0,
                db.queryForObject(
                        "select count(*) from sys_user_role where user_id=?", Integer.class, id));
        call(400, "POST", AUTH + "login", null, Map.of("username", name, "password", newPass));
        post("user/create", Map.of("username", name, "password", PASSWORD, "nickname", "再次创建"));
    }

    @Test
    @Order(10)
    void pageLimitsAndGrantRollback() throws Exception {
        call(400, "GET", SYS + "user/page?pageSize=101", root, null);
        assertEquals(
                1,
                get(SYS + "user/page?status=ENABLED&username=" + NAME, root)
                        .path("total")
                        .asLong());
        roles(reader);
        call(
                400,
                "POST",
                SYS + "permission/assign-user-role",
                root,
                Map.of("userId", uid, "roleIds", List.of(Long.MAX_VALUE)));
        assertEquals(
                reader,
                get(SYS + "permission/list-user-roles?userId=" + uid, root).get(0).asLong());
        call(200, "DELETE", SYS + "role/delete?id=" + reader, root, null);
        assertTrue(get(SYS + "permission/list-user-roles?userId=" + uid, root).isEmpty());
    }

    @Test
    @Order(11)
    void openApiGroups() throws Exception {
        for (String group : List.of("admin", "client")) {
            var request =
                    HttpRequest.newBuilder(
                                    URI.create(
                                            "http://127.0.0.1:" + port + "/v3/api-docs/" + group))
                            .build();
            var response = client.send(request, HttpResponse.BodyHandlers.ofString());
            assertEquals(200, response.statusCode());
            var spec = json.readTree(response.body());
            assertEquals(group.equals("admin") ? 28 : 10, spec.path("paths").size());
            assertTrue(spec.path("components").path("securitySchemes").has("miledock-token"));
        }
    }
}
