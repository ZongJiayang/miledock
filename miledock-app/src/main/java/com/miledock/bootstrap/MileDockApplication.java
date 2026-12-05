package com.miledock.bootstrap;

import org.apache.ibatis.annotations.Mapper;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** 装配各模块的 Spring 组件，在持久化包中注册带 @Mapper 的接口并启用缓存。 */
@EnableCaching
@MapperScan(basePackages = "com.miledock.infrastructure.persistence", annotationClass = Mapper.class)
@SpringBootApplication(scanBasePackages = "com.miledock")
public class MileDockApplication {
    public static void main(String[] args) { SpringApplication.run(MileDockApplication.class, args); }
}
