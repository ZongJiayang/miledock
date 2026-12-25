# MyBatis-Plus 代码生成器

使用 JDK 25 和 Maven，从已有 PostgreSQL 表生成持久层代码。生成器单独运行，依赖版本继承仓库根 POM。

在终端设置 `DB_URL`、`DB_USER` 和 `DB_PASSWORD`，指向已建表的开发数据库。可使用只读账号。然后从仓库根目录运行以下命令。

```sh
mvn -f tools/miledock-codegen/pom.xml compile exec:java "-Dexec.args=auth auth_app,auth_login_policy public"
```

三个参数依次为业务模块的包名片段、用英文逗号分隔的实际表名、数据库模式。省略第三个参数时使用 `public`。生成时去掉类名中的模块表前缀，例如 `auth_app` 生成 `AppDO` 和 `AppMapper`。

每次运行会在 `tools/miledock-codegen/target/generated-code/` 下创建一个独立目录。Java 文件按 `dal.dataobject` 和 `dal.mapper` 分包，Mapper 继承 `BaseMapperX`，XML 位于 `src/main/resources/mapper/<模块>/`。表和字段注释来自数据库。

将生成结果作为持久层起点。复制到业务模块前，按表结构复核主键、字段类型和注释。采用标准审计字段的表应复用 `BaseDO` 并删除重复字段。Service 和 Controller 按对应业务规则实现。

[MyBatis-Plus 官方生成器指南](https://baomidou.com/guides/new-code-generator/)
