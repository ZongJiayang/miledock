package com.miledock.config;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaCheckLogin;
import com.miledock.application.rbac.RoleService;
import org.springframework.web.method.HandlerMethod;
import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.stp.StpInterface;
import cn.dev33.satoken.stp.StpUtil;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import java.util.List;

/** 通过 Sa-Token 执行接口权限注解，从 PostgreSQL 读取主体的有效授权。 */
@Configuration
public class WebConfig implements WebMvcConfigurer, StpInterface {
    private final RoleService roles;

    public WebConfig(RoleService roles) { this.roles = roles; }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 登录用于取得首个令牌，错误分派也需放行，以保留原始错误响应。
        registry.addInterceptor(new SaInterceptor(handler -> {
            StpUtil.checkLogin();
            // 带注解的接口已经由 SaInterceptor 校验。未声明策略的新入口仍要求系统管理员。
            if (handler instanceof HandlerMethod method
                    && (method.hasMethodAnnotation(SaCheckPermission.class)
                        || method.getBeanType().isAnnotationPresent(SaCheckPermission.class)
                        || method.hasMethodAnnotation(SaCheckLogin.class))) return;
            StpUtil.checkRole("ADMIN");
        }))
            // 按具体入口分流，平台 Cookie 仅由账户服务验证，其余路由继续执行后台策略。
            .excludePathPatterns("/platform/v1/accounts", "/platform/v1/sessions",
                "/platform/v1/sessions/current", "/platform/v1/me")
            .addPathPatterns("/**").excludePathPatterns("/api/v1/auth/login", "/error");
    }

    @Override
    public List<String> getRoleList(Object loginId, String loginType) {
        return roles.activeRoles(loginId.toString());
    }

    @Override
    public List<String> getPermissionList(Object loginId, String loginType) {
        return roles.effectivePermissions(loginId.toString());
    }
}
