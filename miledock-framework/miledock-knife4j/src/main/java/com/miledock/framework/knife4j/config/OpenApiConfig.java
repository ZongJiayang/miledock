package com.miledock.framework.knife4j.config;

import io.swagger.v3.oas.models.*;
import io.swagger.v3.oas.models.security.*;

import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.*;

/** 管理端和用户端文档使用同一请求头。 */
@Configuration
@ConditionalOnProperty(name = "springdoc.api-docs.enabled", havingValue = "true")
public class OpenApiConfig {
    @Bean
    GroupedOpenApi admin() {
        return group("admin");
    }

    @Bean
    GroupedOpenApi client() {
        return group("client");
    }

    private GroupedOpenApi group(String name) {
        return GroupedOpenApi.builder().group(name).pathsToMatch("/" + name + "-api/**").build();
    }

    @Bean
    OpenAPI api(@Value("${sa-token.token-name}") String token) {
        return new OpenAPI()
                .components(
                        new Components()
                                .addSecuritySchemes(
                                        token,
                                        new SecurityScheme()
                                                .name(token)
                                                .in(SecurityScheme.In.HEADER)
                                                .type(SecurityScheme.Type.APIKEY)))
                .addSecurityItem(new SecurityRequirement().addList(token));
    }
}
