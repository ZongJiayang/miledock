package com.miledock.module.auth.framework;

import java.util.List;

/** 由应用服务端声明的应用编码与受保护路由。 */
public record AuthAppRoute(String appCode, List<String> patterns) {
    public AuthAppRoute {
        patterns = List.copyOf(patterns);
    }
}
