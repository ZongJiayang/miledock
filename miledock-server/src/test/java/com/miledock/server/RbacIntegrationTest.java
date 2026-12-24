package com.miledock.server;

import static org.junit.jupiter.api.Assertions.*;

import cn.dev33.satoken.annotation.SaCheckLogin;

import com.miledock.framework.common.result.CommonResult;
import com.miledock.module.auth.framework.AuthAppRoute;
import com.miledock.module.system.service.permission.PermissionResourceScanner;
import com.miledock.module.user.api.role.RoleCodes;
import com.miledock.module.user.constant.permission.UserPermissions;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.*;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** 真实 HTTP、独立数据库与 Redis 集成验收，每次使用全新 schema。 */
@EnabledIfSystemProperty(named = "integration", matches = "true")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(RbacIntegrationTest.FixtureAppConfiguration.class)
@ActiveProfiles("test")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class RbacIntegrationTest {
    private static final String RUN = UUID.randomUUID().toString().replace("-", "");
    private static final String PASSWORD = UUID.randomUUID().toString();
    private static final String NAME = "member" + RUN;
    private static final String ADMIN = "root" + RUN;
    private static final String AUTH = "/client-api/auth/",
            APPS = "/admin-api/auth/app/",
            SYS = "/admin-api/system/",
            PROFILE = "/client-api/user/profile/";
    private final JdbcTemplate db;
    private final StringRedisTemplate redis;
    private final PermissionResourceScanner permissionScanner;
    private final JsonMapper json = JsonMapper.builder().build();
    private final HttpClient client = HttpClient.newHttpClient();
    private String root, token;
    private long uid, reader, auditor, query, logs;
    @LocalServerPort int port;

    @Autowired
    RbacIntegrationTest(
            JdbcTemplate db,
            StringRedisTemplate redis,
            PermissionResourceScanner permissionScanner) {
        this.db = db;
        this.redis = redis;
        this.permissionScanner = permissionScanner;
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
        try (Connection connection = DriverManager.getConnection(url, user, pass);
                Statement sql = connection.createStatement()) {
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
                "spring.data.redis.password",
                () -> System.getenv().getOrDefault("TEST_REDIS_PASSWORD", ""));
        props.add(
                "spring.data.redis.port",
                () -> Integer.parseInt(System.getenv().getOrDefault("TEST_REDIS_PORT", "56382")));
        props.add("spring.data.redis.database", () -> 14);
        props.add("miledock.bootstrap.username", () -> ADMIN);
        props.add("miledock.bootstrap.password", () -> PASSWORD);
    }

    private JsonNode call(int expected, String method, String path, String auth, Object data)
            throws Exception {
        HttpRequest.Builder req =
                HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                        .timeout(Duration.ofSeconds(15))
                        .header("Content-Type", "application/json");
        if (auth != null) req.header("miledock-token", auth);
        HttpResponse<String> res =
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
        JsonNode body = json.readTree(res.body());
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

    private JsonNode loginApp(int expected, String name, String appCode) throws Exception {
        return call(
                expected,
                "POST",
                AUTH + "login",
                null,
                Map.of("username", name, "password", PASSWORD, "appCode", appCode));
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
        assertEquals(33, db.queryForObject("select count(*) from sys_menu", Integer.class));
        assertEquals(1, db.queryForObject("select count(*) from auth_app", Integer.class));
        assertEquals(
                1,
                db.queryForObject(
                        "select count(*) from auth_app where app_key='system'"
                                + " and status='ENABLED' and not deleted",
                        Integer.class));
        root = login(ADMIN);
        call(401, "GET", SYS + "user/page", null, null);
        assertTrue(get(SYS + "user/page", root).path("total").asLong() > 0);
        JsonNode systemMenu = get(AUTH + "get-menu-tree", root).get(0);
        assertEquals("/system", systemMenu.path("path").asString());
        assertEquals(7, systemMenu.path("children").size());
    }

    @Test
    @Order(2)
    void registerAndRejectDuplicates() throws Exception {
        Map<String, String> req = Map.of("username", NAME, "password", PASSWORD, "nickname", "成员");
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
        status("menu", query, "DISABLED");
        call(403, "GET", SYS + "user/page", token, null);
        status("menu", query, "ENABLED");
        get(SYS + "user/page", token);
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
        long superRole =
                db.queryForObject(
                        "select id from sys_role where code=?", Long.class, RoleCodes.SUPER_ADMIN);
        call(
                409,
                "POST",
                SYS + "role/create",
                root,
                Map.of(
                        "name",
                        "保留编码",
                        "code",
                        RoleCodes.SUPER_ADMIN,
                        "sort",
                        0,
                        "status",
                        "ENABLED"));
        call(
                400,
                "POST",
                SYS + "permission/assign-role-menu",
                root,
                Map.of("roleId", superRole, "menuIds", List.of()));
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
                Map.of("userId", uid, "roleIds", List.of(superRole)));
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
        Map<String, Object> data = new HashMap<>();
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
        Map<String, Object> button = menu(child, "BUTTON");
        button.put("permission", "system:example:query");
        long node = post("menu/create", button).asLong();
        assign(reader, node);
        Map<String, Object> cycle = menu(child, "DIRECTORY");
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
            HttpRequest request =
                    HttpRequest.newBuilder(
                                    URI.create(
                                            "http://127.0.0.1:" + port + "/v3/api-docs/" + group))
                            .build();
            HttpResponse<String> response =
                    client.send(request, HttpResponse.BodyHandlers.ofString());
            assertEquals(200, response.statusCode());
            JsonNode spec = json.readTree(response.body());
            assertEquals(group.equals("admin") ? 33 : 11, spec.path("paths").size());
            if (group.equals("admin")) {
                assertTrue(spec.path("paths").path(APPS + "create").has("post"));
            }
            assertTrue(spec.path("components").path("securitySchemes").has("miledock-token"));
        }
    }

    @Test
    @Order(12)
    void scansActualRoutesAndSeededDatabaseWithoutChangingGrants() throws Exception {
        List<Map<String, Object>> grants =
                db.queryForList("select role_id, menu_id from sys_role_menu order by id");
        List<Map<String, Object>> bindings =
                db.queryForList("select user_id, role_id from sys_user_role order by id");
        PermissionResourceScanner.Report clean = permissionScanner.scan();
        assertEquals(44, clean.routes().size());
        assertEquals(
                33, clean.routes().stream().filter(PermissionResourceScanner.Route::admin).count());
        assertEquals(
                3,
                clean.routes().stream()
                        .filter(route -> route.path().startsWith(APPS))
                        .filter(route -> route.roles().contains(RoleCodes.SUPER_ADMIN))
                        .count());
        assertEquals(
                3,
                clean.routes().stream()
                        .filter(PermissionResourceScanner.Route::publicRoute)
                        .count());
        assertEquals(25, clean.codePermissions().size());
        assertTrue(
                clean.codePermissions()
                        .containsAll(
                                Set.of(
                                        "auth:app:query",
                                        "auth:app:create",
                                        "auth:app:update",
                                        "auth:app:update-status")));
        assertEquals(clean.codePermissions(), clean.databasePermissions());
        assertAll(
                () -> assertTrue(clean.missingResources().isEmpty()),
                () -> assertTrue(clean.duplicateResources().isEmpty()),
                () -> assertTrue(clean.unreferencedResources().isEmpty()),
                () -> assertTrue(clean.invalidCodes().isEmpty()),
                () -> assertTrue(clean.unusedConstants().isEmpty()),
                () -> assertTrue(clean.missingConstants().isEmpty()),
                () -> assertTrue(clean.missingAuthorization().isEmpty()),
                () -> assertTrue(clean.ambiguousPublic().isEmpty()),
                () -> assertTrue(clean.ambiguousAuthorization().isEmpty()));

        long id =
                db.queryForObject(
                        "select id from sys_menu where permission=?",
                        Long.class,
                        UserPermissions.QUERY);
        String unused = "system:legacy:query";
        try {
            db.update("update sys_menu set permission=? where id=?", unused, id);
            PermissionResourceScanner.Report drift = permissionScanner.scan();
            assertEquals(Set.of(UserPermissions.QUERY), drift.missingResources());
            assertEquals(Set.of(unused), drift.unreferencedResources());
            assertEquals(
                    grants,
                    db.queryForList("select role_id, menu_id from sys_role_menu order by id"));
            assertEquals(
                    bindings,
                    db.queryForList("select user_id, role_id from sys_user_role order by id"));
        } finally {
            db.update("update sys_menu set permission=? where id=?", UserPermissions.QUERY, id);
        }
    }

    @Test
    @Order(13)
    void persistsAutomaticAuditsWithoutCredentialsAndKeepsFailedWrites() throws Exception {
        long start =
                db.queryForObject("select coalesce(max(id),0) from sys_operation_log", Long.class);
        String password = UUID.randomUUID().toString();
        long id =
                post(
                                "user/create",
                                Map.of(
                                        "username",
                                        "audit" + RUN,
                                        "password",
                                        password,
                                        "nickname",
                                        "审计"))
                        .asLong();
        get(SYS + "user/get?id=" + id, root);
        call(
                400,
                "POST",
                SYS + "user/create",
                root,
                Map.of("username", "audit" + RUN, "password", password, "nickname", "审计"));
        call(200, "PUT", SYS + "user/update-status", root, Map.of("id", id, "status", "DISABLED"));
        call(200, "DELETE", SYS + "user/delete?id=" + id, root, null);
        List<Map<String, Object>> rows =
                db.queryForList(
                        "select module, action, method, success, request_info, trace_id"
                                + " from sys_operation_log where id>? order by id",
                        start);
        assertEquals(4, rows.size());
        assertEquals(
                List.of("POST", "POST", "PUT", "DELETE"),
                rows.stream().map(row -> row.get("method")).toList());
        assertEquals(
                List.of(true, false, true, true),
                rows.stream().map(row -> row.get("success")).toList());
        assertEquals("用户管理", rows.getFirst().get("module"));
        assertEquals("新增用户", rows.getFirst().get("action"));
        assertEquals(
                "DELETE /admin-api/system/user/delete id=" + id,
                rows.getLast().get("request_info"));
        assertFalse(rows.toString().contains(password));
        assertFalse(rows.toString().contains(root));
        assertTrue(rows.stream().allMatch(row -> row.get("trace_id") != null));
    }

    @Test
    @Order(14)
    void registersAppsAndProtectsTheBuiltInSystemApp() throws Exception {
        String name = "appuser" + RUN;
        long regularId =
                call(
                                200,
                                "POST",
                                AUTH + "register",
                                null,
                                Map.of("username", name, "password", PASSWORD, "nickname", "应用测试"))
                        .asLong();
        String regularToken = login(name);
        Map<String, String> registration =
                Map.of("appCode", "catalog-only", "name", "待接入", "description", "仅登记");
        call(401, "POST", APPS + "create", null, registration);
        call(403, "POST", APPS + "create", regularToken, registration);

        long appOperator = createRole("app_operator");
        long createButton =
                db.queryForObject(
                        "select id from sys_menu where permission='auth:app:create'", Long.class);
        assign(appOperator, createButton);
        post(
                "permission/assign-user-role",
                Map.of("userId", regularId, "roleIds", List.of(appOperator)));
        call(403, "POST", APPS + "create", regularToken, registration);

        long id = call(200, "POST", APPS + "create", root, registration).asLong();
        assertTrue(id > 0);
        call(409, "POST", APPS + "create", root, registration);
        JsonNode app = get(APPS + "get?id=" + id, root);
        assertEquals("catalog-only", app.path("appCode").asString());
        assertEquals("待接入", app.path("name").asString());
        assertEquals("仅登记", app.path("description").asString());
        assertEquals("DISABLED", app.path("status").asString());

        call(
                200,
                "PUT",
                APPS + "update",
                root,
                Map.of("id", id, "name", "仍待接入", "description", "更新说明"));
        assertEquals("更新说明", get(APPS + "get?id=" + id, root).path("description").asString());
        call(400, "PUT", APPS + "update-status", root, Map.of("id", id, "status", "ENABLED"));
        loginApp(403, name, "catalog-only");
        loginApp(403, name, "unknown-app");

        long system =
                db.queryForObject("select id from auth_app where app_key='system'", Long.class);
        call(400, "PUT", APPS + "update-status", root, Map.of("id", system, "status", "DISABLED"));
        get(SYS + "user/page", root);
        assertEquals("ENABLED", get(APPS + "get?id=" + system, root).path("status").asString());
    }

    @Test
    @Order(15)
    void isolatesAppSessionsAndKeepsRevocationAfterReenable() throws Exception {
        String endpoint = "/client-api/fixture/check";
        long fixture =
                call(
                                200,
                                "POST",
                                APPS + "create",
                                root,
                                Map.of("appCode", "fixture", "name", "接入测试应用"))
                        .asLong();
        loginApp(403, ADMIN, "fixture");
        Map<String, Object> enabled = Map.of("id", fixture, "status", "ENABLED");
        call(200, "PUT", APPS + "update-status", root, enabled);
        JsonNode session = loginApp(200, ADMIN, "fixture");
        String fixtureToken = session.path("token").asString();
        assertFalse(fixtureToken.isBlank());
        assertNotEquals(root, fixtureToken);
        assertTrue(session.path("expiresIn").asLong() > 0);
        assertTrue(get(endpoint, fixtureToken).asBoolean());

        call(401, "GET", endpoint, null, null);
        call(403, "GET", endpoint, root, null);
        call(403, "GET", SYS + "user/page", fixtureToken, null);
        call(403, "GET", APPS + "page", fixtureToken, null);
        call(403, "GET", AUTH + "get-permission-info", fixtureToken, null);
        call(403, "GET", AUTH + "get-menu-tree", fixtureToken, null);

        call(200, "PUT", APPS + "update-status", root, Map.of("id", fixture, "status", "DISABLED"));
        call(403, "GET", endpoint, fixtureToken, null);
        loginApp(403, ADMIN, "fixture");
        call(200, "PUT", APPS + "update-status", root, enabled);
        call(403, "GET", endpoint, fixtureToken, null);
        assertTrue(
                get(endpoint, loginApp(200, ADMIN, "fixture").path("token").asString())
                        .asBoolean());
        get(SYS + "user/page", root);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FixtureAppConfiguration {
        @Bean
        AuthAppRoute fixtureAppRoute() {
            return new AuthAppRoute("fixture", List.of("/client-api/fixture/**"));
        }

        @Bean
        FixtureController fixtureController() {
            return new FixtureController();
        }
    }

    @TestComponent
    @RestController
    static class FixtureController {
        @GetMapping("/client-api/fixture/check")
        //@SaCheckLogin
        public CommonResult<Boolean> check() {
            return CommonResult.success(true);
        }
    }
}
