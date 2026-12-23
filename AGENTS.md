# MileDock 开发规则

- 保持 Java 25、Spring Boot 4.1.x、Maven 多模块单体、MVC 三层架构。只允许 server 打可执行包。版本由根 POM 管理，升级先核实 Maven Central 和官方兼容性。禁止擅自更换技术栈。
- framework 下 common、web、mybatis、redis、satoken、knife4j、log 不依赖业务。modules 的依赖方向为 auth → system → user，auth 可调用 user。禁止跨模块访问表、DO、Mapper、内部 Service。以 Api → ApiImpl → Service 和 DTO 通信。禁止循环依赖。
- 业务包 com.miledock.module.模块，下设 controller.admin/client.功能.vo、service.功能、dal.dataobject/mapper/redis、api.功能.dto、convert.功能、enums。按需建包。Controller 做校验、授权、调用 Service。Service 与实现同包，管理事务。简单 CRUD 用 MyBatis-Plus，复杂 SQL 在 resources/mapper 下参数化，禁止拼接输入和 N+1。
- 使用 PostgreSQL 16+、HikariCP、Spring Data Redis + Lettuce、Sa-Token、Jackson 3、Jakarta Validation、Lombok、MapStruct、SLF4J + Logback。禁用 Hutool、Spring Security、Flyway、Liquibase、Fastjson、Springfox、Smart-Doc、微服务组件、消息队列、Elasticsearch、XXL-Job 和 Kubernetes。不引入 DDD、Repository、CQRS 或事件溯源。
- 手工维护 sql/schema.sql 和 data.sql。小写下划线、bigint identity、timestamptz、中文表字段注释、无物理外键、逻辑删除配合部分唯一索引。关系可物理删除。禁止启动时迁移、重建和明文密码。
- UTF-8、中文 JavaDoc 和 DO 字段注释、构造器注入。类名大驼峰，方法属性小驼峰，常量大写下划线。按 ReqVO、RespVO、DTO、DO、Mapper、Service、ServiceImpl、Convert 命名。
- Controller 使用原生 MVC、OpenAPI 和 Sa-Token 注解，统一 CommonResult。简单参数保留校验，语义复杂时加 @Parameter。管理端每个方法声明 @SaCheckPermission，高风险操作同时声明 @SaCheckRole，用户端受保护接口使用 @SaCheckLogin。个人资源从上下文获取身份。
- 权限标识由所属模块的 `constant.permission` 包管理，格式为 `模块:资源:操作`。内置角色使用 `user.api.role.RoleCodes`。新增管理接口同步维护按钮 SQL 和鉴权测试。开发环境默认检查 MVC 权限声明、常量和数据库资源。授权变更直接由 PostgreSQL 生效，Redis 用于会话及限流。
- 管理端 POST、PUT、PATCH、DELETE 默认审计。使用 @OperationLog 显式覆盖，文档名称来自 @Tag 和 @Operation。审计只记录受控摘要，禁止日志输出密码、Token 和敏感配置。
- 根目录执行 `mvn clean verify`。独立 PostgreSQL 和 Redis 准备好后执行 `mvn clean verify -Dintegration=true`。不得清空开发数据。环境及启动见 README，详细规则见 docs/architecture.md、development.md、database.md、rbac.md。
