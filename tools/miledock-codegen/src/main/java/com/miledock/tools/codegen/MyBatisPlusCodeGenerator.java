package com.miledock.tools.codegen;

import com.baomidou.mybatisplus.generator.FastAutoGenerator;
import com.baomidou.mybatisplus.generator.config.OutputFile;
import com.baomidou.mybatisplus.generator.config.rules.IColumnType;
import com.baomidou.mybatisplus.generator.engine.FreemarkerTemplateEngine;
import com.baomidou.mybatisplus.generator.model.ClassAnnotationAttributes;
import org.apache.ibatis.annotations.Mapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 根据 PostgreSQL 表结构生成 MileDock 持久层代码。 */
public final class MyBatisPlusCodeGenerator {

    private static final IColumnType OFFSET_DATE_TIME = new IColumnType() {
        @Override
        public String getType() {
            return OffsetDateTime.class.getSimpleName();
        }

        @Override
        public String getPkg() {
            return OffsetDateTime.class.getName();
        }
    };

    private MyBatisPlusCodeGenerator() {
    }

    /** 按业务模块、表名列表及可选的数据库模式生成持久层代码。 */
    public static void main(String[] args) throws IOException {
        if (args.length < 2 || args.length > 3) {
            throw new IllegalArgumentException("用法：<业务模块> <表名[,表名...]> [数据库模式，默认 public]");
        }
        String module = args[0];
        String schema = args.length == 3 ? args[2] : "public";
        if (!module.matches("[a-z][a-z0-9]*") || !schema.matches("[a-z_][a-z0-9_]*")
                || !args[1].matches("[a-z_][a-z0-9_]*(,[a-z_][a-z0-9_]*)*")) {
            throw new IllegalArgumentException("模块名、数据库模式和表名必须使用小写标识符，多个表名用英文逗号分隔");
        }
        List<String> tables = List.of(args[1].split(","));
        Set<String> unmatchedTables = new LinkedHashSet<>(tables);
        String url = requiredEnv("DB_URL");
        if (!url.startsWith("jdbc:postgresql:")) {
            throw new IllegalArgumentException("DB_URL 必须为 PostgreSQL JDBC URL");
        }
        String username = requiredEnv("DB_USER");
        String password = requiredEnv("DB_PASSWORD");

        // 每次生成单独的预览目录，便于比对生成结果和现有业务代码。
        Path outputRoot = Path.of(System.getProperty("miledock.codegen.output", "target/generated-code"))
                .toAbsolutePath().normalize();
        Files.createDirectories(outputRoot);
        Path output = Files.createTempDirectory(outputRoot, module + "-");

        FastAutoGenerator.create(url, username, password)
                .dataSourceConfig(builder -> builder
                        .schema(schema)
                        // PostgreSQL JDBC 将 timestamptz 也报告为 TIMESTAMP，按数据库类型名保留时区语义。
                        .typeConvertHandler((globalConfig, registry, column) ->
                                "timestamptz".equals(column.getTypeName())
                                        ? OFFSET_DATE_TIME : registry.getColumnType(column)))
                .globalConfig(builder -> builder
                        .author("MileDock")
                        .disableOpenDir()
                        .outputDir(output.resolve("src/main/java").toString()))
                .packageConfig(builder -> builder
                        .parent("com.miledock.module")
                        .moduleName(module)
                        .entity("dal.dataobject")
                        .mapper("dal.mapper")
                        .pathInfo(Map.of(OutputFile.xml,
                                output.resolve("src/main/resources/mapper").resolve(module).toString())))
                .strategyConfig(builder -> {
                    builder.addInclude(tables).addTablePrefix(module + "_").enableSkipView();
                    builder.entityBuilder()
                            .formatFileName("%sDO")
                            .enableLombok(new ClassAnnotationAttributes("@Getter", "lombok.Getter"),
                                    new ClassAnnotationAttributes("@Setter", "lombok.Setter"));
                    builder.mapperBuilder()
                            .superClass("com.miledock.framework.mybatis.mapper.BaseMapperX")
                            .mapperAnnotation(Mapper.class);
                    builder.serviceBuilder().disable();
                    builder.controllerBuilder().disable();
                })
                .injectionConfig(builder -> builder.beforeOutputFile(
                        (table, model) -> unmatchedTables.remove(table.getName())))
                .templateEngine(new FreemarkerTemplateEngine())
                .execute();
        if (!unmatchedTables.isEmpty()) {
            throw new IllegalArgumentException("数据库模式 " + schema + " 中未匹配到表：" + unmatchedTables);
        }
        System.out.println("生成目录：" + output);
    }

    private static String requiredEnv(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("请设置环境变量 " + name);
        }
        return value;
    }
}
