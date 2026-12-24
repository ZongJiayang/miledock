package com.miledock.framework.redis.config;

import org.springframework.context.annotation.*;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.*;

import tools.jackson.databind.JsonNode;

/** 字符串键和固定 JSON 树值，不启用动态类型。 */
@Configuration
public class RedisConfig {
    @Bean
    RedisTemplate<String, JsonNode> redisTemplate(RedisConnectionFactory factory) {
        RedisTemplate<String, JsonNode> template = new RedisTemplate<>();
        template.setConnectionFactory(factory);
        template.setDefaultSerializer(new JacksonJsonRedisSerializer<>(JsonNode.class));
        template.setKeySerializer(RedisSerializer.string());
        template.setHashKeySerializer(RedisSerializer.string());
        return template;
    }
}
