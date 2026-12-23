# MileDock

单个 Maven 工程，使用 JDK 25、Spring Boot 4、MyBatis-Plus 和 PostgreSQL。当前示例仅管理业务用户资料，未接入登录、权限和 Redis 会话。服务默认监听本机，接入鉴权前请勿对外开放。

## 本地运行

1. 将 `JAVA_HOME` 指向 JDK 25，执行 `./mvnw clean verify`。测试用 H2 的 PostgreSQL 兼容模式执行 Flyway 迁移，测试数据随事务回滚。
2. 准备独立的 PostgreSQL 空库。设置 `DB_URL`、`DB_USERNAME`、`DB_PASSWORD`，默认连接 `jdbc:postgresql://localhost:5432/miledock`，用户为 `miledock`。应用启动时由 Flyway 建表。旧系统的数据库包含其他迁移记录，请勿直接复用。
3. 执行 `./mvnw spring-boot:run`。Windows 可使用 `.\mvnw.cmd`。

在 PowerShell 中创建、读取和筛选用户。

```powershell
$users = 'http://127.0.0.1:8080/api/v1/users'
$created = Invoke-RestMethod -Uri $users -Method Post -ContentType 'application/json' -Body '{"username":"alice","displayName":"Alice"}'
Invoke-RestMethod -Uri "$users/$($created.data.id)"
(Invoke-RestMethod -Uri "$users/page?pageNo=1&pageSize=10&username=ali&status=ENABLED").data
```

响应结构为 `{code, message, data}`，成功码为 0。分页数据含 `total` 和 `list`，按用户名、ID 升序。默认第一页，每页 10 条，最多 200 条。内部查询可使用 `PageParam.PAGE_SIZE_NONE`，HTTP 请求不允许传入 -1。

## 新增业务模块

以 `src/main/java/com/miledock/module/user` 为例。每个业务模块在同一个包下组织入口、用例、领域和持久化代码。

| 位置 | 职责 |
| --- | --- |
| `controller/vo` 与 `controller` | 校验请求，把分页参数和筛选条件转交给 Service，将结果转为响应 VO |
| `service` 与 `service/impl` | 定义用例接口，编排事务，在返回前将 DO 转为领域对象或读模型 |
| `domain` 与 `domain/query` | 维护业务规则与查询条件，保持纯 Java |
| `mapper` | 放置带表映射注解的 DO 和 Mapper，使用类型安全的列引用筛选和排序 |

通用响应、分页和异常放在 `common`。技术配置与 MyBatis-Plus 扩展放在 `framework`。两者都不能引用业务模块。跨模块调用只依赖对方的 Service 接口，需要共享数据时在提供方的 `api/dto` 中定义契约。依赖规则由 `ArchitectureTest` 检查。

数据库变更在 `src/main/resources/db/migration` 追加版本脚本。仅在查询复杂时添加 `src/main/resources/mapper/<业务名>/*Mapper.xml`。
