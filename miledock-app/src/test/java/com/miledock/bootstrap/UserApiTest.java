package com.miledock.bootstrap;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {"spring.datasource.url=jdbc:h2:mem:testdb;DB_CLOSE_DELAY=-1", "spring.security.user.password=test-secret"})
class UserApiTest {
    @Autowired TestRestTemplate client;
    @Test void userLifecycleAndSecurity() {
        assertEquals(HttpStatus.UNAUTHORIZED, client.getForEntity("/api/v1/users/00000000-0000-0000-0000-000000000000", String.class).getStatusCode());
        var admin = client.withBasicAuth("admin", "test-secret");
        var body = Map.of("username", "alice", "displayName", "Alice");
        var created = admin.postForEntity("/api/v1/users", body, Map.class);
        assertEquals(HttpStatus.CREATED, created.getStatusCode());
        String path = created.getHeaders().getLocation().toString();
        assertEquals("ENABLED", created.getBody().get("status"));
        assertEquals(HttpStatus.CONFLICT, admin.postForEntity("/api/v1/users", body, String.class).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, admin.postForEntity("/api/v1/users", Map.of("username", "!", "displayName", "Alice"), String.class).getStatusCode());
        assertEquals("DISABLED", admin.postForEntity(path + "/disable", null, Map.class).getBody().get("status"));
        assertEquals("DISABLED", admin.getForEntity(path, Map.class).getBody().get("status"));
        assertEquals(HttpStatus.NOT_FOUND, admin.getForEntity("/api/v1/users/00000000-0000-0000-0000-000000000000", String.class).getStatusCode());
    }
}
