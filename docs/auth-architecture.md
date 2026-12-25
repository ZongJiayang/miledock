# Auth 模块架构设计

## 当前实现

首期交付统一账号与应用登记的服务端能力。安装时在目标 PostgreSQL schema 中手工执行 [Auth 建表脚本](../sql/miledock_auth_schema.sql)。脚本保留原有业务表，并登记内置 `system` 应用。已有平台菜单及角色表时，脚本补齐应用管理菜单、按钮和超级管理员授权。

- `AccountApi` 提供查询、幂等开户、关闭、解除和会话版本校验。调用方在服务端验证业务身份归属及复用授权后调用。身份归属使用来源、命名空间、类型和业务主键。
- `PasswordAccountService` 提供已核验用户名授权、账号级密码更新和按身份验密。调用方负责密码变更授权、应用准入和登录限流。业务身份授权通过专门的关系表保存。验密只读取现存关联。
- 应用管理提供分页、详情、登记、修改名称和说明以及启停接口。新应用登记后默认为停用。服务端声明 `AuthAppRoute` 后才能启用。停用递增应用会话版本，重新启用后需要重新签发令牌。
- `AppSessionService` 为已验证的业务主体签发应用范围会话，并在受保护请求上核对服务端路由、应用状态和会话版本。Auth 托管身份还校验账号与身份版本。

应用管理接口保留超级管理员及按钮权限校验，完整的管理端授权及审计仍依赖 System 权限提供器和审计实现。注册及存量账号迁移由平台接入流程负责。

### 登录与验票接口

| 方法和路径 | 请求 | 返回 |
|---|---|---|
| `POST /client-api/auth/login` | JSON 传策略所需的字段。可选 `appCode` 和 `policyCode` 默认取 `system` 和 `password`。 | `token`、`expiresIn`、`refreshToken` 和 `refreshExpiresIn`，有效期单位为秒。 |
| `POST /client-api/auth/login/challenge` | JSON 传 `policyCode` 和可选 `appCode`。验证码还需要 `identityType` 和 `identifier`。 | 五分钟有效的 `challengeId`。第三方登录另返回 `state` 和 `authorizationUrl`。 |
| `POST /client-api/auth/refresh` | JSON 传 `refreshToken` 和登录使用的 `appCode`，省略编码时使用 `system`。 | 新访问令牌和一次性刷新令牌及各自有效期，响应结构与登录一致。 |
| `POST /open-api/auth/verify-token` | 请求头 `miledock-token` 传待验的访问令牌，`miledock-service-token` 传网关凭据。JSON 传由网关路由确定的 `appCode`。 | 目标应用、账号主键、账号身份关联主键及业务身份的来源、范围、类型和主键。 |

执行建表脚本后，内置 `system` 应用拥有以下策略。登录服务读取应用配置并选择策略，统一模板依次校验必填参数、验证凭据、匹配已有身份并签发令牌。同一标识匹配多个有效身份时拒绝登录。关闭身份、更新密码、冻结账号或停用应用都会使相关令牌失效。

| 策略编码 | 登录请求字段 | 渠道准备 |
|---|---|---|
| `password` | `username`、`password` | 由可信业务流程绑定用户名并设置密码。 |
| `otp` | `identityType`、`identifier`、`challengeId`、`verificationCode` | 调用挑战接口发送到已核验的邮箱或带国际区号的手机号。验证码成功后立即失效，连续错误五次作废。 |
| `lark`、`tuji` | `challengeId`、`state`、`authorizationCode` | 调用挑战接口，在当前浏览器会话保存 `challengeId`，然后跳转 `authorizationUrl`。回调中核对本地保存的 `state`，并把回调 `code` 作为 `authorizationCode` 提交。 |

第三方挑战标识仅由发起授权的一方保存，授权回调只使用服务端登记的地址。飞书通过 PKCE 换取用户令牌后读取 `open_id`。兔迹按既有换票契约读取 `outerUser.userId`。可信业务流程使用 `LoginIdentityService.grantVerified` 为验证码绑定 `GLOBAL` 命名空间中的 `EMAIL` 或 `PHONE`，为第三方绑定 `LARK:<clientId>` 或 `TUJI:<clientId>` 命名空间中的 `OPEN_ID`。持有验证码或授权码的请求无法创建账号或绑定标识。 [飞书 OAuth 授权流程](https://open.feishu.cn/document/uAjLw4CM/uYjL24iN/mobile-app)

| 渠道 | 服务端环境变量 |
|---|---|
| 验证码 | `MILEDOCK_AUTH_OTP_DELIVERY_URL`、`MILEDOCK_AUTH_OTP_DELIVERY_TOKEN`、`MILEDOCK_AUTH_OTP_DIGEST_KEY` |
| 飞书 | `MILEDOCK_AUTH_LARK_CLIENT_ID`、`MILEDOCK_AUTH_LARK_CLIENT_SECRET`、`MILEDOCK_AUTH_LARK_REDIRECT_URI` |
| 兔迹 | `MILEDOCK_AUTH_TUJI_CLIENT_ID`、`MILEDOCK_AUTH_TUJI_CLIENT_SECRET`、`MILEDOCK_AUTH_TUJI_REDIRECT_URI`、`MILEDOCK_AUTH_TUJI_AUTHORIZATION_URL`、`MILEDOCK_AUTH_TUJI_TOKEN_URL` |

验证码投递服务接收带 Bearer 凭据的 HTTPS POST，请求体为 `type`、`recipient`、`code`、`expiresIn`，接受请求后返回 2xx。验证码摘要密钥应独立生成且不少于 32 字符。兔迹授权地址模板使用提供方要求的参数名，模板值至少包含 `{state}`、`{redirectUri}`，客户端标识可用 `{clientId}`。

网关的服务凭据通过环境变量 `MILEDOCK_AUTH_VERIFY_SERVICE_TOKEN` 配置，由 Auth 与网关共享并通过 HTTPS 传输。空配置时拒绝验票请求。验票核对访问令牌、应用、策略、账号和身份状态，读取 Redis 会话而不续期。当前访问令牌是 Sa-Token 的不透明令牌。

刷新令牌与登录应用、策略和身份版本绑定，访问令牌过期后仍可以在刷新窗口内续签。每次续签消费旧刷新令牌，客户端应同时替换两个令牌。刷新窗口从初次登录开始计算，轮换时保留截止时间。缩短策略的刷新有效期后，后续续签也会按新上限校验。

账号解除时通过状态更新释放标识、停用凭据并清空哈希。自定义业务 SQL 位于 Auth 模块的 `resources/mapper/auth`。

使用独立测试库时可运行 `mvn -pl miledock-server -am test -Dauth.integration=true`。默认使用本地 PostgreSQL 的 `miledock_test` 数据库和 55472 端口，以及 Redis 的 56382 端口。可通过 `AUTH_TEST_DB_URL`、`TEST_DB_USER`、`TEST_DB_PASSWORD` 和 `TEST_REDIS_PORT` 覆盖。Redis 需支持 `SET KEEPTTL` 和 `GETDEL`。集成测试替换供应商 HTTP 响应。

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
| `GET /admin-api/auth/app/login-policies?appId={id}` | 查询应用登录策略 | `auth:app:query` |
| `PUT /admin-api/auth/app/login-policy` | 按应用内策略编码新增或修改登录策略 | `auth:app:update-login-policy` |

按策略选择认证方式和登录标识。`PASSWORD` 使用 `USERNAME`，`OTP` 可选 `EMAIL`、`PHONE` 或两者，`LARK` 和 `TUJI` 使用 `OPEN_ID`。策略中的 `subjectSource`、`subjectScope` 和 `subjectType` 必须匹配应用接入时登记的身份范围。渠道凭据仍由环境变量提供。

`accessTokenTtl` 和 `refreshTokenTtl` 均使用正整数秒。签发的访问令牌同时受全局 `SESSION_TIMEOUT` 上限约束。停用策略或修改认证方式、登录标识、业务身份范围时会停用旧策略记录，使该策略下既有的挑战和令牌失效。内置 `system` 应用保留默认密码策略供管理员登录。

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

应用成员关系和 SSO 按后续接入需求单独规划。
