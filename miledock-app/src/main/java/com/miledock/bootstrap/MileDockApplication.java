package com.miledock.bootstrap;

import com.miledock.infrastructure.persistence.identity.UserMapper;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** 装配各模块的 Spring 组件，扫描用户持久化映射并启用缓存。 */
@EnableCaching
@MapperScan(basePackageClasses = UserMapper.class)
@SpringBootApplication(scanBasePackages = "com.miledock")
public class MileDockApplication {
    public static void main(String[] args) { SpringApplication.run(MileDockApplication.class, args); }
}
