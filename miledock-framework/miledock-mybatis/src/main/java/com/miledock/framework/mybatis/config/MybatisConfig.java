package com.miledock.framework.mybatis.config;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.miledock.framework.common.model.CurrentUser;

import org.apache.ibatis.reflection.MetaObject;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.OffsetDateTime;

/** 分页和操作人自动填充。 */
@Configuration
@MapperScan("com.miledock.module.*.dal.mapper")
public class MybatisConfig {
    @Bean
    MybatisPlusInterceptor pagination() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        PaginationInnerInterceptor page = new PaginationInnerInterceptor(DbType.POSTGRE_SQL);
        page.setMaxLimit(100L);
        interceptor.addInnerInterceptor(page);
        return interceptor;
    }

    @Bean
    MetaObjectHandler audit(CurrentUser user) {
        return new MetaObjectHandler() {
            public void insertFill(MetaObject meta) {
                setFieldValByName("creator", user.id(), meta);
                setFieldValByName("createTime", OffsetDateTime.now(), meta);
                updateFill(meta);
            }

            public void updateFill(MetaObject meta) {
                setFieldValByName("updater", user.id(), meta);
                setFieldValByName("updateTime", OffsetDateTime.now(), meta);
            }
        };
    }
}
