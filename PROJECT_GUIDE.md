# MileDock 项目结构与功能复用指南

> 面向后续 AI coding 和维护者。新增或修改能力时同步维护本文。开发约束以 `AGENTS.md` 为准，启动示例见 `README.md`。

## 1. 项目当前是什么

MileDock 是 Java 25、Spring Boot 4.1.3、Maven 多模块的分层单体。轻应用平台已提供注册、登录、退出和个人资料读写，后台另有业务用户资料创建、查询与禁用。智能体相关包目前仅声明领域边界。

平台账号 Account、业务用户资料 User 和后台管理员是三个独立概念。平台登录不产生后台角色，同名的 User 也不自动关联平台账号。

### 轻应用平台账号复用入口

| 层次 | 新增文件与职责 |
|---|---|
| api、trigger | `account/AccountApi` 定义协议，`http/AccountController` 处理同源检查、Cookie、CSRF 和资料响应。路径与示例见 [平台账号接口](README.md#平台账号接口) |
| application | `account/AccountService` 编排注册事务、口令校验、独立会话与本人资料操作。后续平台功能从已验证会话取得账号 ID |
| domain | `account/Account` 维护资料约束与会话版本规则。`AccountRepository`、`AccountPasswords`、`AccountSessions` 定义存储和外部能力 |
| infrastructure | `account/Argon2AccountPasswords` 处理口令，`account/RedisAccountSessions` 以令牌摘要定位八小时会话。`persistence/account/AccountMapper` 与同名 XML 读写 PostgreSQL |
| app | `WebConfig` 按明确路径分流平台和后台鉴权。`AccountApiTest` 覆盖真实 HTTP、账号与凭证事务、会话隔离和越权防护 |

`V2026122201__platform_accounts.sql` 创建 `md_account` 和 `md_account_identity`。注册时登录名规范为小写，凭证唯一冲突会回滚整个事务。更新显示名时按本人 ID、状态和会话版本限定写入。停用账号时应同时递增 session_version，确保重新启用后旧会话仍不可使用。

## 2. 原有模块与业务资料目录

平台账号文件见第 1 节。下方列出原有目录与资料管理链路，树中 `#` 后是对应职责。

```text
miledock/  # 项目根目录
├── .gitattributes  # 自动文本处理；Windows 脚本 CRLF、mvnw LF。
├── .gitignore  # 忽略模块 target/、IDE 文件、data/、.env 等本地产物。
├── AGENTS.md  # 层次边界、JDK/Maven、验证和 Git 提交规则。
├── PROJECT_GUIDE.md  # 本文；后续开发先查现有能力、复用入口与未实现边界。
├── README.md  # 启动、curl 示例、分层概览及未来领域说明。
├── miledock-api/  # HTTP 请求、响应协议
│   ├── pom.xml  # 协议模块，引入 Jakarta Validation 注解 API。
│   └── src/  # 源码与资源目录
│       └── main/  # 生产代码与运行资源
│           └── java/  # Java 源码，按包组织
│               └── com/  # Java 包命名空间
│                   └── miledock/  # 项目统一包前缀
│                       └── api/  # 对外协议
│                           ├── auth/  # 管理员身份认证
│                           │   ├── LoginRequest.java  # 管理员登录请求，包含用户名与密码。
│                           │   └── LoginResponse.java  # 登录响应，返回 token。
│                           ├── identity/  # 用户创建入参与用户响应，不承担业务编排。
│                           │   ├── CreateUserRequest.java  # 创建请求 record：用户名必填且为 3–32 位字母、数字或下划线；显示名称非空白且最多 64 个字符。
│                           │   └── UserResponse.java  # 用户响应 record：id、username、displayName、status；不暴露数据库版本。
│                           └── response/  # HTTP 错误响应协议。
│                               └── ErrorResponse.java  # 错误响应 record：code、message。
├── miledock-app/  # 启动、安全、运行配置、集成测试
│   ├── pom.xml  # 装配入口与适配器，引入 PostgreSQL、Flyway、Sa-Token Redis、缓存和测试。
│   └── src/  # 源码与资源目录
│       ├── main/  # 生产代码与运行资源
│       │   ├── java/  # Java 源码，按包组织
│       │   │   └── com/  # Java 包命名空间
│       │   │       └── miledock/  # 项目统一包前缀
│       │   │           ├── bootstrap/  # 应用启动类；同名测试包承载集成测试。
│       │   │           │   └── MileDockApplication.java  # 启动应用，扫描组件和用户 Mapper，启用 Spring Cache。
│       │   │           └── config/  # 安全装配配置。
│       │   │               └── WebConfig.java  # 注册 Sa-Token MVC 拦截器，将内置管理员身份映射到 ADMIN 角色。
│       │   └── resources/  # 运行配置与资源
│       │       └── application.yml  # 配置 PostgreSQL、Redis、管理员凭证、令牌和 Mapper XML 路径。
│       └── test/  # 测试代码目录
│           ├── java/  # Java 源码，按包组织
│           │   └── com/  # Java 包命名空间
│           │       └── miledock/  # 项目统一包前缀
│           │           └── bootstrap/  # 应用启动类；同名测试包承载集成测试。
│           │               ├── UserApiTest.java  # 真实 HTTP 验证登录、登出、401/403、业务用户生命周期及 Redis 会话、缓存。
│           │               └── UserRepositoryTest.java  # PostgreSQL 集成测试，验证重复禁用不增版本、旧版本无法覆盖新状态。
│           └── resources/  # 配置或数据库资源
│               └── application-test.yml  # 测试专用 PostgreSQL、Redis、管理员配置。
├── miledock-application/  # 用例编排、事务、应用结果
│   ├── pom.xml  # 应用模块，依赖 domain、Spring Context 和事务支持。
│   └── src/  # 源码与资源目录
│       └── main/  # 生产代码与运行资源
│           └── java/  # Java 源码，按包组织
│               └── com/  # Java 包命名空间
│                   └── miledock/  # 项目统一包前缀
│                       └── application/  # 应用层
│                           ├── auth/  # 管理员身份认证
│                           │   └── AdminCredentials.java  # 校验配置中的管理员账号和密码。
│                           └── identity/  # 用户创建、查询、禁用用例及应用层结果转换。
│                               ├── UserApplicationService.java  # create/get/disable 用例；写操作事务、查询只读事务；统一加载用户并报告 USER_NOT_FOUND。
│                               └── UserResult.java  # 应用层输出 record，通过 from(User) 转换领域对象，避免入口直接使用实体。
├── miledock-domain/  # 领域对象、业务规则、仓储接口
│   ├── pom.xml  # 领域模块，依赖 types；JUnit 仅用于测试。
│   └── src/  # 源码与资源目录
│       ├── main/  # 生产代码与运行资源
│       │   └── java/  # Java 源码，按包组织
│       │       └── com/  # Java 包命名空间
│       │           └── miledock/  # 项目统一包前缀
│       │               └── domain/  # 领域层
│       │                   ├── agent/  # 仅声明智能体草稿、发布版本和能力绑定边界。
│       │                   │   └── package-info.java  # 仅注释说明 agent 领域边界，无业务实现。
│       │                   ├── audit/  # 仅声明业务操作和访问审计边界。
│       │                   │   └── package-info.java  # 仅注释说明审计边界，无审计记录实现。
│       │                   ├── credential/  # 仅声明凭证元数据、使用范围、撤销规则边界；约定不暴露明文密钥。
│       │                   │   └── package-info.java  # 仅注释说明凭证边界，无密钥存储或撤销实现。
│       │                   ├── identity/  # 业务用户领域；测试包验证用户行为。
│       │                   │   ├── model/  # 业务用户实体、状态和不变量。
│       │                   │   │   ├── User.java  # 用户实体；统一校验字段，create 生成 UUID、ENABLED 状态与版本 0，restore 从存储重建，disable 改为 DISABLED。
│       │                   │   │   └── UserStatus.java  # 用户状态枚举：ENABLED、DISABLED。
│       │                   │   └── repository/  # 用户仓储接口，不绑定存储技术。
│       │                   │       └── UserRepository.java  # 存储契约：按 ID 查询、新增、保存；查无结果返回 Optional。
│       │                   ├── integration/  # 仅声明 MCP 等连接、工具目录和授权范围边界。
│       │                   │   └── package-info.java  # 仅注释说明 integration 领域边界，无 MCP 连接实现。
│       │                   ├── model/  # 仅声明模型接入配置和模型选择规则边界；区别于用户实体所在的 identity.model。
│       │                   │   └── package-info.java  # 仅注释说明模型配置边界，无模型调用实现。
│       │                   ├── runtime/  # 仅声明会话、消息、任务、调用、审批和产物生命周期边界。
│       │                   │   └── package-info.java  # 仅注释说明运行时边界，无会话、任务或产物实现。
│       │                   ├── skill/  # 仅声明技能内容、版本和空间安装边界。
│       │                   │   └── package-info.java  # 仅注释说明 skill 领域边界，无业务实现。
│       │                   └── workspace/  # 仅声明工作空间、资源归属和成员范围边界。
│       │                       └── package-info.java  # 仅注释说明工作空间边界，无成员或权限实现。
│       └── test/  # 测试代码目录
│           └── java/  # Java 源码，按包组织
│               └── com/  # Java 包命名空间
│                   └── miledock/  # 项目统一包前缀
│                       └── domain/  # 领域层
│                           └── identity/  # 业务用户领域；测试包验证用户行为。
│                               └── UserTest.java  # 两个单元测试：新用户启用及重复禁用；非法用户名拒绝。
├── miledock-infrastructure/  # 数据库持久化、SQL、Spring AI 客户端依赖
│   ├── pom.xml  # 引入领域、MyBatis-Plus Boot 4 starter 及 Spring AI ChatClient。
│   └── src/  # 源码与资源目录
│       └── main/  # 生产代码与运行资源
│           ├── java/  # Java 源码，按包组织
│           │   └── com/  # Java 包命名空间
│           │       └── miledock/  # 项目统一包前缀
│           │           └── infrastructure/  # 基础设施层
│           │               └── persistence/  # 数据库持久化适配
│           │                   └── identity/  # 用户仓储的 MyBatis-Plus 实现与数据库映射。
│           │                       ├── MybatisUserRepository.java  # 实现领域仓储，执行主键查询、创建和带版本条件的保存。
│           │                       ├── UserMapper.java  # 继承 BaseMapper，通过接口参数绑定 XML 写操作。
│           │                       └── UserRow.java  # 映射 md_user 数据行，并重建 User 领域对象。
│           └── resources/  # 运行配置与资源
│               ├── db/  # 数据库资源
│               │   └── migration/  # 按版本执行的 Flyway 脚本
│               │       └── V1__create_user.sql  # Flyway 首次迁移，创建用户表与用户名、状态、版本约束。
│               └── mapper/  # MyBatis XML 映射
│                   └── identity/  # 业务用户资料
│                       └── UserMapper.xml  # 按用户名处理唯一键冲突，按 ID 和版本更新状态。
├── miledock-trigger/  # HTTP 入口和异常转换
│   ├── pom.xml  # 引入协议、应用层、Web MVC、校验与 Sa-Token Boot 4 starter。
│   └── src/  # 源码与资源目录
│       └── main/  # 生产代码与运行资源
│           └── java/  # Java 源码，按包组织
│               └── com/  # Java 包命名空间
│                   └── miledock/  # 项目统一包前缀
│                       └── trigger/  # 入口协议层
│                           ├── exception/  # 将业务异常、部分请求异常转换为 HTTP 错误。
│                           │   └── GlobalExceptionHandler.java  # 将登录、角色、业务和请求校验异常转换为 HTTP 状态与错误体。
│                           └── http/  # HTTP 路由、入参校验、响应组装。
│                               ├── AuthController.java  # 校验登录请求，创建和注销 Sa-Token 登录态。
│                               └── UserController.java  # 三个用户 HTTP 接口；调用应用服务，将 UserResult 转 UserResponse，创建返回 201 和 Location。
├── miledock-types/  # 公共基础异常
│   ├── pom.xml  # 公共类型模块，无直接依赖。
│   └── src/  # 源码与资源目录
│       └── main/  # 生产代码与运行资源
│           └── java/  # Java 源码，按包组织
│               └── com/  # Java 包命名空间
│                   └── miledock/  # 项目统一包前缀
│                       └── types/  # 公共基础类型
│                           └── exception/  # 跨层使用的业务异常及错误码载体。
│                               └── BusinessException.java  # 运行时业务异常，携带 code 与消息，供领域、应用、仓储和入口共享。
└── pom.xml  # 聚合七个模块，管理 Java 25、Boot 4 和 Spring AI 版本，校验 Java 与 Maven 版本。
```

编写本文时，`mvnw`、`mvnw.cmd`、`.mvn/wrapper/maven-wrapper.properties` 已在工作区暂存删除，因此未列入当前目录树。它们在 HEAD 中分别是 Unix Wrapper、Windows Wrapper、Maven 下载配置（Maven 3.9.9）。README 和 AGENTS 仍约定使用 Wrapper；这处工作区差异不代表已完成构建方式迁移。

## 3. 模块依赖与调用链

模块直接依赖（箭头表示“依赖”）：

```text
app → trigger、infrastructure（另含 Flyway、PostgreSQL、Redis、测试依赖）
trigger → api、application（另含 Web MVC、Validation、Sa-Token）
application → domain（另含 Spring Context、事务）
infrastructure → domain（另含 MyBatis-Plus、Spring AI ChatClient）
domain → types（测试使用 JUnit）
api → Jakarta Validation API
types → 无直接依赖
```

运行调用链：`UserController → UserApplicationService → User / UserRepository → MybatisUserRepository → md_user`。
返回链：`User → UserResult → UserResponse`。不要让入口直接操作数据库，也不要让领域依赖 Spring、Web、数据库或 AI SDK。

## 4. 已有功能清单与复用入口

| 序号 | 已实现能力 | 后续开发应复用的位置 |
| --- | --- | --- |
| 1 | 创建业务用户，生成 UUID，默认 ENABLED | `UserApplicationService.create`、`User.create` |
| 2 | 按 UUID 查询业务用户 | `UserApplicationService.get`、`UserRepository.findById` |
| 3 | 禁用业务用户；领域重复禁用保持 DISABLED | `UserApplicationService.disable`、`User.disable`；已禁用时跳过保存，顺序重试不递增数据库版本 |
| 4 | 用户名格式与显示名称校验 | `CreateUserRequest` 做入口校验；`User` 保证领域不变量，直接调用应用服务也不会绕过规则 |
| 5 | 用户名唯一性与重复冲突反馈 | `V1__create_user.sql` 的 UNIQUE、`MybatisUserRepository.add` |
| 6 | 用户资料 PostgreSQL 持久化、从数据库重建实体 | `MybatisUserRepository`、`User.restore`；MyBatis-Plus 主键映射 |
| 7 | 更新的乐观锁保护，拒绝旧版本覆盖 | `MybatisUserRepository.save` 的 ID + version 条件与 version 自增 |
| 8 | 写用例事务及查询只读事务 | `UserApplicationService` 的 `@Transactional` |
| 9 | 业务异常码与 HTTP 错误转换 | `BusinessException`、`ErrorResponse`、`GlobalExceptionHandler` |
| 10 | Sa-Token 管理员登录、退出与 ADMIN 角色检查 | `WebConfig`、`AuthController`、`application.yml`，与业务 User 独立 |
| 11 | 请求/应用结果/领域对象分离及转换 | `CreateUserRequest`、`UserResult.from`、控制器的响应转换 |
| 12 | 启动装配、配置覆盖、Flyway 结构迁移和可执行 JAR | `MileDockApplication`、`application.yml`、`V1__create_user.sql`、app POM |
| 13 | 领域、HTTP 全链路、仓储并发回归测试 | 平台账户测试见第 1 节，业务资料测试见目录树 |

Spring Cache 使用 RedisCacheManager（默认 TTL 五分钟），Sa-Token 单独管理一小时登录态。Spring AI ChatClient 可供基础设施适配器复用，当前没有模型调用接口。

### 后台 HTTP 契约

登录接口公开，其余业务接口使用请求头 `miledock-token`，要求 ADMIN 角色。

| 方法与路径 | 输入 | 成功行为 |
| --- | --- | --- |
| `POST /api/v1/auth/login` | JSON：username、password | 200；返回 token |
| `POST /api/v1/auth/logout` | 当前令牌 | 204；注销会话 |
| `POST /api/v1/users` | JSON：`username`、`displayName` | 201；Location 为 `/api/v1/users/{id}`；返回用户响应 |
| `GET /api/v1/users/{id}` | UUID 路径参数 | 200；返回用户响应 |
| `POST /api/v1/users/{id}/disable` | UUID 路径参数，无需请求体 | 200；返回 DISABLED 用户响应 |

用户响应字段：`id`、`username`、`displayName`、`status`。目前没有用户列表、分页、改名、重新启用或删除接口。

| 错误码 | HTTP 状态 | 来源 |
| --- | --- | --- |
| `INVALID_REQUEST` | 400 | DTO 校验、参数类型、请求体解析失败 |
| `INVALID_USERNAME` | 400 | User 用户名不满足规则 |
| `INVALID_DISPLAY_NAME` | 400 | User 显示名称不满足规则 |
| `USER_NOT_FOUND` | 404 | 应用服务查询不到用户 |
| `USERNAME_EXISTS` | 409 | 插入时数据库重复键异常 |
| `USER_CONFLICT` | 409 | 保存时版本条件不匹配或目标记录不存在 |

登录凭证错误（INVALID_CREDENTIALS）、未登录（UNAUTHENTICATED）返回 401，缺少角色（FORBIDDEN）返回 403，均使用 ErrorResponse。当前异常处理器也没有统一接管所有未知异常。

### 存储与配置

业务资料表 `md_user`：`id VARCHAR(36)` 主键，`username VARCHAR(32)` 非空且唯一，`display_name VARCHAR(64)` 非空，`status VARCHAR(16)` 仅允许 ENABLED/DISABLED，`version BIGINT` 非空默认 0。

`save` 在数据库递增版本，但不会回写实体的 final version；同一个已保存对象不能直接当作新版本继续保存，需要重新读取。响应不含 version，当前 HTTP API 没有客户端版本协商。

下表列出默认环境变量。使用宝塔开发服务时显式启用 `local`；连接地址、连接池参数和本地凭证的读取方式见 [README 的宝塔开发环境说明](README.md#连接宝塔开发环境)。

| 环境变量 | 默认值与作用 |
| --- | --- |
| `SERVER_ADDRESS` | `127.0.0.1`，监听地址 |
| `SERVER_PORT` | `8080`，监听端口 |
| `DB_URL` | `jdbc:postgresql://localhost:5432/miledock`，PostgreSQL 数据库 |
| `DB_USERNAME` | `miledock`，数据库账号 |
| `DB_PASSWORD` | 必填，数据库密码 |
| `ADMIN_USERNAME` | `admin`，管理员名称 |
| `ADMIN_PASSWORD` | 必填，管理员密码 |
| `REDIS_URL` | `redis://localhost:6379/0`，会话与缓存服务 |

## 5. 尚未实现的功能：不要误判为可复用能力

- Agent 草稿、发布、版本管理、能力绑定。
- Skill 内容、版本管理和空间安装。
- MCP 服务连接、工具发现、工具调用和工具授权。
- 模型供应商接入、模型选择和大模型调用；Spring AI ChatClient 已引入基础设施层。
- 凭证加密存储、密钥管理、使用范围控制和撤销。
- Workspace、多租户、成员管理、组织与资源级授权。
- Conversation、消息、Run、任务执行、调用记录、审批、Artifact。
- 业务审计记录、审计查询。
- 平台账号密码找回、第三方应用授权与 openId。业务用户状态与平台账号、后台管理员仍相互独立。
- 前端页面、用户列表/分页/搜索/编辑/删除/重新启用。
- 队列、异步长任务调度与文件/对象存储。

上述领域包是扩展方向，不存在可直接调用的服务或适配器。新需求到来时按实际用例实现，不预建空实现。

## 6. 后续 AI coding 使用顺序

1. 先读 `AGENTS.md` 和本文，定位已有能力；涉及用户用例先查 `UserApplicationService`，涉及规则先查 `User`。
2. 修改 HTTP 契约在 api 和 trigger；编排与事务在 application；业务不变量在 domain；存储和外部接入在 infrastructure；启动与配置在 app。
3. 通过领域仓储接口访问持久化，跨领域通过明确接口交互，不访问其他领域的数据库实现。简单查询复用 BaseMapper，自定义 SQL 复用 Mapper XML。
4. 修改用户流程时同步检查 DTO、应用服务、实体、仓储、SQL、异常映射和对应测试；新能力完成后更新本文的文件及能力清单。
5. 使用 JDK 25 和 Maven Wrapper，提交前执行 `./mvnw clean verify`；父 POM 会要求 JDK 25。Wrapper 若被删除，先确认构建入口现状。
6. 每个完成并验证的功能或修复单独本地提交，消息使用中文；仅提交相关变更，保留其他工作区改动，仅按用户要求推送。
