package com.miledock.config;

import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.stp.StpInterface;
import cn.dev33.satoken.stp.StpUtil;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import java.util.List;

/** 配置管理接口的访问规则，将内置管理员的会话身份映射为 ADMIN 角色。 */
@Configuration
public class WebConfig implements WebMvcConfigurer, StpInterface {
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 登录用于取得首个令牌，错误分派也需放行，以保留原始错误响应。
        registry.addInterceptor(new SaInterceptor(handler -> StpUtil.checkRole("ADMIN")))
            // 按具体入口分流，平台 Cookie 仅由账户服务验证，其余路由继续执行后台策略。
            .excludePathPatterns("/platform/v1/accounts", "/platform/v1/sessions",
                "/platform/v1/sessions/current", "/platform/v1/me")
            .addPathPatterns("/**").excludePathPatterns("/api/v1/auth/login", "/error");
    }

    @Override
    public List<String> getRoleList(Object loginId, String loginType) {
        return "admin".equals(loginId) ? List.of("ADMIN") : List.of();
    }

    @Override
    public List<String> getPermissionList(Object loginId, String loginType) {
        return List.of();
    }
}
