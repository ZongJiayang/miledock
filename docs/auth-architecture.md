# Auth 模块架构设计

## 当前实现

首期交付统一账号与应用登记的服务端能力。安装时在目标 PostgreSQL schema 中手工执行 [Auth 建表脚本](../sql/miledock_auth_schema.sql)。脚本保留原有业务表，并登记内置 `system` 应用。已有平台菜单及角色表时，脚本补齐应用管理菜单、按钮和超级管理员授权。

- `AccountApi` 提供查询、幂等开户、关闭、解除和会话版本校验。调用方在服务端验证业务身份归属及复用授权后调用。身份归属使用来源、命名空间、类型和业务主键。
- `PasswordAccountService` 提供已核验用户名授权、账号级密码更新和按身份验密。调用方负责密码变更授权、应用准入和登录限流。业务身份授权通过专门的关系表保存。验密只读取现存关联。
- 应用管理提供分页、详情、登记、修改名称和说明以及启停接口。新应用登记后默认为停用。服务端声明 `AuthAppRoute` 后才能启用。停用递增应用会话版本，重新启用后需要重新签发令牌。
- `AppSessionService` 为已验证的业务主体签发应用范围会话，并在受保护请求上核对服务端路由、应用状态和会话版本。Auth 托管身份还校验账号与身份版本。

当前分支缺少原平台登录和注册入口、System 权限提供器以及审计实现。应用管理接口保留超级管理员及按钮权限校验。HTTP 登录、授权和审计联调依赖这些平台能力接回。应用身份范围与认证策略的表结构已预留，认证渠道执行和存量账号迁移属于后续接入工作。

使用独立测试库时可运行 `mvn -pl miledock-server -am test -Dauth.integration=true`。默认使用本地测试数据库 `miledock_test` 的 55472 端口，可通过 `AUTH_TEST_DB_URL`、`TEST_DB_USER` 和 `TEST_DB_PASSWORD` 覆盖。测试使用独立 schema。

## 平台接入目标

首期建设统一账号登录和应用注册。`system` 是当前唯一接入的后端应用，与 Auth 运行在同一个 MileDock 单体中。应用注册由平台管理员发起，用户注册仍走现有公开注册入口。

## 模块职责

| 模块 | 职责 |
|---|---|
| `user` | 维护 `sys_user`、`sys_account`、个人资料、密码和用户状态，通过 UserApi 提供账号注册和凭据验证。 |
| `auth` | 编排账号注册和登录，维护应用登记，校验应用准入，签发和管理 Sa-Token 会话，记录登录日志。 |
| `system` | 作为首个受保护的应用，维护后台的角色、菜单、按钮和授权关系，按现有规则判断用户能做什么。 |

沿用 `auth → system → user` 的编译依赖方向。Auth 通过 `UserApi` 验证账号，通过 `PermissionApi` 保留现有注册默认角色和客户端权限查询。应用范围由 Auth 的 MVC 拦截器校验，System 的 Controller 继续通过原生 Sa-Token 注解执行业务鉴权。System 成为接入应用只需要登记记录和服务端路由绑定。

## 账号体系

- 平台用户沿用 `sys_user.id` 作为登录主体和 RBAC 关联键。`sys_account` 继续保存当前用户名和密码凭据。现有公开接口、用户 ID 以及用户名唯一规则均沿用。
- 注册用户时沿用现有注册事务和 `system` 的普通用户默认角色。登录阶段验证已有账号和用户状态。
- 同一平台账号可在不同应用登录。首期启用的账号均可尝试登录已接入且启用的应用，访问具体资源仍需满足应用自身的授权。应用成员关系等出现独立用户范围需求时再建设。

## 应用登记

Auth 使用 `auth_app` 表，应用登记与用户账号复用同一个 PostgreSQL 实例。新库手工执行 `sql/schema.sql` 和 `sql/data.sql`。已有 MileDock 基础库手工执行 [Auth 完整安装及升级 SQL](../sql/upgrade-auth-app.sql)，创建或升级应用登记和登录日志，补齐内置应用和管理权限。

| 字段 | 规则 |
|---|---|
| `id` | bigint identity 内部主键。 |
| `app_key` | 稳定、全局唯一的应用标识，对外字段名为 `appCode`，创建后固定。使用小写字母开头，由小写字母、数字和短横线组成，最长 64 字符。 |
| `name`、`description` | 显示名称和可选说明。 |
| `status` | `ENABLED` 或 `DISABLED`。新登记的应用默认为停用，完成服务端绑定后方可启用。 |
| 内置应用标识 | 服务端按固定编码 `system` 计算 `builtin`，已有列结构直接复用。 |
| `session_version` | bigint，初始为 1。应用停用时与状态一起更新，用于作废此前签发的令牌。 |
| 审计字段 | 沿用项目的创建人、更新人、时间及逻辑删除规范。时间用 `timestamptz`。首期应用管理提供停用操作。 |

首条种子数据固定为 `system`，状态为启用。管理应用的后台入口依赖 `system`，因此保护该内置记录的编码、启用状态和删除权限。登记新应用只产生一条目录记录。接入已有认证能力的应用，由服务端绑定对应资源路由，验收后启用。`appCode` 用于识别目标应用，调用者的身份由用户登录态判断。

### 管理接口

接口放在 `auth.controller.admin.app`，由 `system` 范围内的会话访问。权限常量放在 Auth 的 `constant.permission.AppPermissions`。首期仅给 `super_admin` 播种应用管理按钮。写接口同时校验角色、按钮权限和应用状态变更规则，并使用现有自动审计。

| 方法和路径 | 用途 | 权限 |
|---|---|---|
| `GET /admin-api/auth/app/page` | 查询应用列表 | `auth:app:query` |
| `GET /admin-api/auth/app/get` | 查询应用详情 | `auth:app:query` |
| `POST /admin-api/auth/app/create` | 注册应用 | `auth:app:create` |
| `PUT /admin-api/auth/app/update` | 修改名称和说明 | `auth:app:update` |
| `PUT /admin-api/auth/app/update-status` | 启用或停用已登记应用 | `auth:app:update-status` |

## 登录与应用隔离

`POST /client-api/auth/login` 接收可选的 `appCode`，省略时使用 `system`。显式提供的编码按应用登记校验。现有 `miledock-token` 请求头和 `token`、`expiresIn` 响应字段沿用。

```mermaid
sequenceDiagram
    participant C as 客户端
    participant A as Auth
    participant U as UserApi
    participant T as Sa-Token 与 Redis
    C->>A: 用户名、密码、可选 appCode
    A->>A: 检查应用已绑定且启用，执行登录限流
    A->>U: 验证账号与凭据
    U-->>A: 平台用户 ID
    A->>T: 签发 Token，保存应用 ID 和应用版本
    A-->>C: token 与 expiresIn
```

应用范围保存在 Sa-Token 每个登录终端的扩展信息中。同一用户的多个终端各自持有 Token。只有应用上下文保存成功，登录接口才返回令牌。后续请求仅读取已有终端。 [Sa-Token 会话文档](https://sa-token.com/use/session.html)

受保护请求依次执行登录检查、应用范围校验和业务授权。目标应用取自服务端路由绑定。首期将 `/admin-api/system/**`、`/admin-api/auth/**`、个人资料接口，以及现有用户信息、权限信息和菜单树接口绑定到 `system`。客户端提交的应用编码只用于登录时选择目标，资源访问以服务端绑定为准。后续接入应用在服务端显式绑定其路由和授权规则。 [OWASP 访问控制指南](https://cheatsheetseries.owasp.org/cheatsheets/Authorization_Cheat_Sheet.html)

运行时从 PostgreSQL 检查应用状态和版本。停用提交后，下一次访问会被拒绝。重新启用后只接受按当前版本签发的令牌。单端退出保留现有行为，账号停用、删除和凭据变更仍按现有规则撤销该用户的会话。

### 存量会话切换

默认要求旧会话重新登录。已有客户端需要平滑切换时，可在首次部署填写 `miledock.auth.legacy-system-issued-before`，使用切换时间的 ISO 8601 UTC 值，例如 `2026-12-23T08:00:00Z`。切换时间之前签发且仍有效的旧 Token 仅可访问 `system`，兼容窗口到切换时间加全局会话时长时结束。窗口结束前仅为 `system` 签发新 Token。新签发的 Token 始终保存应用信息。

## 首期实现与验收

1. 建立 `auth_app` 和内置 `system` 种子，完成应用管理接口及权限资源。
2. 为现有登录增加 `appCode` 解析和令牌级应用信息，接入 MVC 应用范围校验。
3. 用独立 PostgreSQL 和 Redis 验证默认登录、重复应用编码、应用管理权限、应用范围、停用与恢复、旧会话切换以及现有 RBAC。

首期只建设账号登录与应用登记所需能力。业务身份关联、多渠道认证、应用成员关系、跨系统验票、刷新令牌和 SSO 按后续接入需求单独规划。
