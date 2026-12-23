package com.miledock.framework.web.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.*;

/** 按配置限制浏览器跨域来源。 */
@Configuration
public class WebConfig implements WebMvcConfigurer {
    private final String[] origins;

    public WebConfig(@Value("${miledock.origins:}") String[] origins) {
        this.origins = origins;
    }

    public void addCorsMappings(CorsRegistry registry) {
        if (origins.length > 0)
            registry.addMapping("/**")
                    .allowedOrigins(origins)
                    .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                    .exposedHeaders("X-Trace-Id");
    }
}
