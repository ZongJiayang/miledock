# MileDock 米乐智能体工作台

Java 24 / Maven / Spring Boot 的 DDD 分层单体底座。

## 启动

要求 JDK 24、Maven 3.9+（或使用 Maven Wrapper）。

```bash
./mvnw clean verify
export SPRING_SECURITY_USER_PASSWORD='替换为本地开发密码'
./mvnw -pl miledock-app -am package
java -jar miledock-app/target/miledock-app-0.1.0-SNAPSHOT.jar
```

默认监听 `127.0.0.1:8080`。管理员用户名为 `admin`；未设置密码时 Spring 在启动日志中生成临时密码。

```bash
curl -u "admin:$SPRING_SECURITY_USER_PASSWORD" -H 'Content-Type: application/json' \
  -d '{"username":"alice","displayName":"米乐"}' http://127.0.0.1:8080/api/v1/users
# 将创建结果的 id 替换到以下 URL
curl -u "admin:$SPRING_SECURITY_USER_PASSWORD" http://127.0.0.1:8080/api/v1/users/USER_ID
curl -u "admin:$SPRING_SECURITY_USER_PASSWORD" -X POST http://127.0.0.1:8080/api/v1/users/USER_ID/disable
```

H2 文件数据保存在启动目录的 `data/`。本例管理的 User 是业务用户资料，与启动用的 Basic 管理员身份独立；禁用业务用户不会改变 Basic 登录。此认证仅供本地开发，正式部署需要 TLS、持久化身份认证、组织和资源级授权。

## 分层

- api：请求、响应协议。
- trigger：HTTP 入口和异常转换，不访问数据库。
- application：事务、用例编排。
- domain：用户状态、校验、行为和仓储接口，不依赖 Spring 或数据库。
- infrastructure：JDBC 仓储、唯一约束与乐观锁。
- app：启动、配置、安全装配。
- types：基础异常。

用户链路：UserController → UserApplicationService → User → UserRepository → JdbcUserRepository。
查询结果在 application 转为 UserResult，入口再转换为 UserResponse。数据库映射目前直接在仓储中完成，字段少且仅使用 JDBC，无需额外 PO 和转换器。

## 后续领域

Agent 草稿与发布版本、Skill 版本、MCP 接入、模型、凭证、Workspace、Runtime（Conversation / Run / Artifact）按前期方案扩展。当前没有实现这些功能，也没有接入 AI SDK。

基础设施及长任务能力随实际用例增加，不预建空接口。数据库正式演进时引入迁移工具替代演示用的幂等 schema.sql。
