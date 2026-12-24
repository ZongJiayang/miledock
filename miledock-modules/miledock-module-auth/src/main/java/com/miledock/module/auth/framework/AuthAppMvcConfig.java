package com.miledock.module.auth.framework;

import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_403;
import static com.miledock.framework.common.util.ServiceExceptionUtil.exception;

import com.miledock.framework.satoken.config.SaConfig;
import com.miledock.module.auth.service.auth.AppSessionService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.util.ServletRequestPathUtils;

/** 在框架登录校验之后、业务权限校验之前检查令牌的应用范围。 */
@Configuration
public class AuthAppMvcConfig implements WebMvcConfigurer {
    private final AuthAppRoutes routes;
    private final AppSessionService sessions;
    private final String[] publicPaths;

    public AuthAppMvcConfig(AuthAppRoutes routes, AppSessionService sessions,
                            @Value("${miledock.permit}") String[] publicPaths) {
        this.routes = routes;
        this.sessions = sessions;
        this.publicPaths = publicPaths;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                String appCode = routes.resolve(ServletRequestPathUtils.getParsedRequestPath(request).pathWithinApplication());
                if (!sessions.allows(appCode)) {
                    throw exception(HTTP_403);
                }
                return true;
            }
        }).addPathPatterns("/admin-api/**", "/client-api/**", "/open-api/**")
                .excludePathPatterns(publicPaths)
                .excludePathPatterns("/client-api/auth/logout")
                .order(SaConfig.LOGIN_INTERCEPTOR_ORDER + 1);
    }
}
