# MileDock 开发约定

- 使用 JDK 25、Maven Wrapper；提交前执行 `./mvnw clean verify`。
- Git 提交消息使用中文；每完成并验证一个功能或修复创建本地提交，仅按要求推送。
- trigger 只处理入口协议，通过 application 调用业务，不直接访问数据库。
- application 负责用例编排与事务；业务不变量由 domain 维护。
- domain 不引入 Spring、数据库、Web 或 AI SDK；仓储及外部能力通过接口表达。
- Spring Boot 4；PostgreSQL 使用 Flyway 管理结构，MyBatis-Plus 处理持久化，复杂 SQL 可写 Mapper XML。Redis 用于会话和缓存，Spring AI 依赖限制在适配层。
- infrastructure 实现仓储、模型、MCP 和存储适配；app 负责启动装配。
- 各领域不得访问其他领域的数据库实现；跨领域交互使用明确接口。
- 不为未来需求预建空实现；简单查询允许使用专用读模型。
- 认证身份与业务用户资料当前独立，不能把单管理员 Sa-Token 登录当成完整用户权限系统。
