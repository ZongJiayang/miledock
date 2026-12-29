package com.miledock.module.auth.framework;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.server.PathContainer;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.util.ServletRequestPathUtils;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

import java.util.ArrayList;
import java.util.List;

/** 根据服务端路由声明确定受保护接口所属的应用。 */
public final class AuthAppRoutes {
    private static final PathPatternParser PARSER = new PathPatternParser();
    private static final List<Route> ROUTES = defaultRoutes();

    private AuthAppRoutes() {}

    /** 判断应用是否已声明资源路由。 */
    public static boolean isBound(String appCode) {
        return appCode != null && ROUTES.stream().anyMatch(route -> route.appCode().equals(appCode));
    }

    /** 从当前请求解析应用编码。 */
    public static String currentAppCode() {
        HttpServletRequest request = currentRequest();
        return request == null ? null : resolve(ServletRequestPathUtils.getParsedRequestPath(request).pathWithinApplication());
    }

    /** 未登记路由默认属于平台应用，多个应用匹配同一路由时拒绝访问。 */
    public static String resolve(PathContainer path) {
        List<String> apps = ROUTES.stream().filter(route -> route.pattern().matches(path))
                .map(Route::appCode).distinct().toList();
        return switch (apps.size()) {
            case 0 -> "MILEDOCK";
            case 1 -> apps.getFirst();
            default -> null;
        };
    }

    private static List<Route> defaultRoutes() {
        List<Route> routes = new ArrayList<>();
        routes.add(new Route("MILEDOCK", PARSER.parse("/adminApi/auth/**")));
        routes.add(new Route("MILEDOCK", PARSER.parse("/adminApi/system/**")));
        routes.add(new Route("MILEDOCK", PARSER.parse("/clientApi/auth/**")));
        routes.add(new Route("MILEDOCK", PARSER.parse("/clientApi/user/profile/**")));
        routes.add(new Route("MILEDOCK", PARSER.parse("/clientApi/system/**")));
        return List.copyOf(routes);
    }

    /** 当前请求引用，仅在 MVC 拦截与请求处理期间可用。 */
    private static HttpServletRequest currentRequest() {
        ServletRequestAttributes attributes =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        return attributes == null ? null : attributes.getRequest();
    }

    /** 已解析的应用资源路径。 */
    private record Route(String appCode, PathPattern pattern) {}
}
