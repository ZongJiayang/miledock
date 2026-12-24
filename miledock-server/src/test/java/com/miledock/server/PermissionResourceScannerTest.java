package com.miledock.server;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaCheckRole;
import cn.dev33.satoken.annotation.SaIgnore;
import cn.dev33.satoken.annotation.SaMode;

import com.miledock.module.system.dal.mapper.MenuMapper;
import com.miledock.module.system.service.permission.PermissionResourceCheck;
import com.miledock.module.system.service.permission.PermissionResourceScanner;
import com.miledock.module.user.constant.permission.UserPermissions;

import io.swagger.v3.oas.annotations.Operation;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.List;
import java.util.Set;

/** 从 MVC 注册表验证鉴权声明与数据库资源的差异。 */
class PermissionResourceScannerTest {
    private final MenuMapper menus = mock(MenuMapper.class);

    @Test
    void combinesClassAndMethodChecksAndComparesResourcesReadOnly() {
        when(menus.selectPermissionCodes())
                .thenReturn(
                        List.of(
                                UserPermissions.QUERY,
                                UserPermissions.QUERY,
                                "system:extra:query",
                                " "));
        PermissionResourceScanner.Report report =
                scanner(new String[0], new SecuredController()).scan();
        PermissionResourceScanner.Route detail =
                report.routes().stream()
                        .filter(route -> route.path().endsWith("/detail"))
                        .findFirst()
                        .orElseThrow();

        assertEquals("详情", detail.summary());
        assertEquals(List.of("GET"), detail.methods());
        assertEquals(
                Set.of(UserPermissions.QUERY, UserPermissions.UPDATE, UserPermissions.DELETE),
                detail.permissions());
        assertEquals(Set.of("auditor"), detail.roles());
        assertNotNull(detail.rules().getFirst().login());
        assertEquals(SaMode.OR, detail.rules().get(1).permission().mode());
        assertFalse(report.missingResources().contains(UserPermissions.QUERY));
        assertTrue(report.missingResources().contains(UserPermissions.UPDATE));
        assertEquals(Set.of(" ", "system:extra:query"), report.unreferencedResources());
        assertEquals(Set.of(UserPermissions.QUERY), report.duplicateResources());
        assertEquals(Set.of(" "), report.invalidCodes());
        assertTrue(report.unusedConstants().contains(UserPermissions.CREATE));
        assertTrue(report.missingAuthorization().isEmpty());
        verify(menus, only()).selectPermissionCodes();
    }

    @Test
    void repeatedPermissionUsageIsAllowedAndPublicDriftFailsStartup() {
        when(menus.selectPermissionCodes()).thenReturn(List.of(UserPermissions.QUERY));
        PermissionResourceScanner scanner =
                scanner(
                        new String[] {"/client-api/allowed", "/admin-api/test/missing"},
                        new SecuredController(),
                        new UnsecuredController(),
                        new IgnoredController());
        PermissionResourceScanner.Report report = scanner.scan();
        assertTrue(report.duplicateResources().isEmpty());
        assertEquals(
                Set.of(
                        "GET /admin-api/test/missing",
                        "GET /admin-api/test/ignored",
                        "GET /admin-api/class-ignore/detail"),
                report.missingAuthorization());
        assertEquals(
                Set.of(
                        "GET /admin-api/test/missing",
                        "GET /admin-api/test/ignored",
                        "GET /admin-api/class-ignore/detail"),
                report.ambiguousPublic());
        assertTrue(
                report.routes().stream()
                        .anyMatch(
                                route ->
                                        route.publicRoute()
                                                && route.path().equals("/client-api/allowed")));
        assertThrows(
                IllegalStateException.class,
                new PermissionResourceCheck(scanner)::afterSingletonsInstantiated);
    }

    private PermissionResourceScanner scanner(String[] permits, Object... controllers) {
        WebApplicationContext context =
                MockMvcBuilders.standaloneSetup(controllers)
                        .build()
                        .getDispatcherServlet()
                        .getWebApplicationContext();
        return new PermissionResourceScanner(
                context.getBean(RequestMappingHandlerMapping.class), menus, permits);
    }

    @RestController
    @RequestMapping("/admin-api/test")
    //@SaCheckLogin
    //@SaCheckPermission(UserPermissions.QUERY)
    static class SecuredController {
        @GetMapping("/detail")
        @Operation(summary = "详情")
        //@SaCheckPermission(
                value = {UserPermissions.UPDATE, UserPermissions.DELETE},
                mode = SaMode.OR)
        //@SaCheckRole("auditor")
        public void detail() {}

        @GetMapping("/list")
        //@SaCheckPermission(UserPermissions.QUERY)
        public void list() {}
    }

    @RestController
    static class UnsecuredController {
        @GetMapping("/admin-api/test/missing")
        //@SaCheckLogin
        public void missing() {}

        @GetMapping("/admin-api/test/ignored")
        @SaIgnore
        //@SaCheckPermission(UserPermissions.QUERY)
        public void ignored() {}

        @GetMapping("/client-api/allowed")
        public void allowed() {}
    }

    @RestController
    @RequestMapping("/admin-api/class-ignore")
    @SaIgnore
    static class IgnoredController {
        @GetMapping("/detail")
        //@SaCheckPermission(UserPermissions.QUERY)
        public void detail() {}
    }
}
