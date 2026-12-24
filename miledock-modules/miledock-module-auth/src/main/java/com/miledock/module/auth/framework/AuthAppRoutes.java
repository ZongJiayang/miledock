package com.miledock.module.auth.framework;

import com.miledock.module.auth.service.app.AppService;

import org.springframework.http.server.PathContainer;
import org.springframework.stereotype.Component;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

import java.util.ArrayList;
import java.util.List;

/** 根据服务端路由声明确定受保护接口所属的应用。 */
@Component
public class AuthAppRoutes {
    private final List<Route> routes;

    public AuthAppRoutes(List<AuthAppRoute> configured) {
        List<AuthAppRoute> bindings = new ArrayList<>(configured);
        bindings.add(new AuthAppRoute(AppService.SYSTEM, List.of(
                "/admin-api/auth/**", "/admin-api/system/**", "/client-api/auth/**", "/client-api/user/profile/**")));
        PathPatternParser parser = new PathPatternParser();
        routes = bindings.stream().flatMap(binding -> binding.patterns().stream()
                .map(pattern -> new Route(binding.appCode(), parser.parse(pattern)))).toList();
    }

    /** 判断应用是否已声明资源路由。 */
    public boolean isBound(String appCode) {
        return appCode != null && routes.stream().anyMatch(route -> route.appCode().equals(appCode));
    }

    /** 未登记路由默认属于平台应用，多个应用匹配同一路由时拒绝访问。 */
    public String resolve(PathContainer path) {
        List<String> apps = routes.stream().filter(route -> route.pattern().matches(path))
                .map(Route::appCode).distinct().toList();
        return switch (apps.size()) {
            case 0 -> AppService.SYSTEM;
            case 1 -> apps.getFirst();
            default -> null;
        };
    }

    /** 已解析的应用资源路径。 */
    private record Route(String appCode, PathPattern pattern) {}
}
