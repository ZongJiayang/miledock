# MyBatis-Plus 代码生成器

使用 JDK 25 和 Maven，从已有 PostgreSQL 表生成持久层代码。生成器位于 `miledock-mybatis` 的测试源码中，通过 `codegen` profile 手动运行。

在 [mybatis-codegen.properties](src/test/resources/mybatis-codegen.properties) 配置 JDBC 地址、默认数据库模式、生成包名和作者。也可通过环境变量 `DB_URL` 覆盖 JDBC 地址。账号和密码通过 `DB_USER` 和 `DB_PASSWORD` 提供，可使用只读账号。然后从仓库根目录运行以下命令。

```sh
mvn -pl miledock-framework/miledock-mybatis -am -Pcodegen test-compile "-Dexec.args=auth auth_app,auth_login_policy public"
```

三个参数依次为业务模块的包名片段、用英文逗号分隔的实际表名、数据库模式。省略第三个参数时使用配置文件中的 `jdbc.schema`，初始值为 `public`。生成时去掉类名中的模块表前缀，例如 `auth_app` 生成 `AppDO` 和 `AppMapper`。

每次运行会在 `miledock-framework/miledock-mybatis/target/generated-code/` 下创建一个独立目录。Java 文件按配置的子包分包，Mapper 继承 `BaseMapperX`，XML 位于 `src/main/resources/mapper/<模块>/`。表和字段注释来自数据库。

将生成结果作为持久层起点。复制到业务模块前，按表结构复核主键、字段类型和注释。采用标准审计字段的表应复用 `BaseDO` 并删除重复字段。Service 和 Controller 按对应业务规则实现。

[MyBatis-Plus 官方生成器指南](https://baomidou.com/guides/new-code-generator/)
