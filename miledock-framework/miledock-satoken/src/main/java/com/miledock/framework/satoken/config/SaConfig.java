package com.miledock.framework.satoken.config;

import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.stp.StpUtil;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.*;

/** 默认保护全部业务路径，同时执行方法注解。 */
@Configuration
public class SaConfig implements WebMvcConfigurer {
    private final String[] permit;

    public SaConfig(@Value("${miledock.permit}") String[] permit) {
        this.permit = permit;
    }

    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(
                        new SaInterceptor(handler -> StpUtil.checkLogin()).isAnnotation(false))
                .addPathPatterns("/admin-api/**", "/client-api/**", "/open-api/**")
                .excludePathPatterns(permit);
        registry.addInterceptor(new SaInterceptor());
    }
}
