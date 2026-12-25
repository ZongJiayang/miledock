# 认证与权限

## 账号与登录

sys_user 是身份，code 为稳定 UUID。sys_account 按类型保存标识与凭据。当前仅开放 USERNAME，用户名区分大小写。未来可增加 MOBILE、EMAIL、WECHAT、GITHUB。密码由 JDK PBKDF2WithHmacSHA256 派生，逐账号随机 16 字节盐，600000 次迭代，保存算法、迭代次数、盐和 256 位结果。验证时使用常量时间比较。个人数据只使用登录上下文中的 ID，未知 JSON 字段会触发 400。

```mermaid
sequenceDiagram
    participant C as 客户端
    participant A as AuthService
    participant U as UserApi
    participant S as PermissionApi
    participant R as Redis
    C->>A: register
    A->>U: 写入身份、账号、资料
    A->>S: 绑定 user
    A-->>C: 同事务提交后返回用户编号
    C->>A: login
    A->>R: 原子计数，首次设置 900 秒过期
    A->>U: 校验密码、锁定用户、复核状态和凭据
    alt 登录失败
      A->>A: 独立事务写失败日志
      A-->>C: 统一失败提示
    else 登录成功
      U->>U: 更新最近登录时间及 IP
      A->>R: 清除计数，Sa-Token 签发随机会话
      A-->>C: token、expiresIn
    end
```

每个用户名每窗口最多尝试 5 次，成功清零。使用 miledock-token 请求头，默认 86400 秒，SESSION_TIMEOUT 可覆盖。关闭 Cookie 和请求体取令牌，允许多个独立会话。退出当前登录调用 logout。停用、删除、本人修改密码和管理员重置密码时 kickout 全部终端。凭据更新与签发会话通过同一用户行锁排序。Redis 与 PostgreSQL 无分布式事务，异常回滚时已踢下线的用户可能需要重新登录。

登录可传入 `appCode`，省略时登录内置 `system`。后台路由先校验登录和 Token 所属应用，再执行当前角色及按钮权限。应用登记、启停与旧会话切换见 [Auth 模块架构](auth-architecture.md)。

## 权限计算

```mermaid
flowchart LR
    U[有效用户] --> UR[用户角色]
    UR --> R[有效角色并集]
    R --> RM[角色菜单]
    RM --> M[从有效根递归可达的节点]
    M --> P[去重权限串]
    M --> T[可见目录与菜单树]
    P --> A[SaCheckPermission]
    R --> B[SaCheckRole]
```

- SaInterceptor 默认保护业务路径。StpInterface 先通过 UserApi 检查未删除且启用的身份，再按检查类型从 PostgreSQL 读取角色或权限。多角色权限取并集，过滤空值和非法标识并去重。菜单权限与角色编码按字面值校验，拒绝通配符。MyBatis 一级缓存限定语句范围。
- Redis 只保留会话和登录计数。权限不写入 Token，也没有 Redis 权限副本。授权变更提交后的下一次检查直接读取新结果，消除了事务后清键与并发旧值回填的窗口。已有请求继续运行。Redis 或 PostgreSQL 出错时，受保护请求失败。
- 禁用父级会使整个子树的权限失效。visible 只决定菜单展示。不可见目录或未授权目录下的已授权可见菜单会提升到根。完整管理树含按钮和禁用项。排序按 sort、id 升序。
- 授权请求整体替换，自动去重，空数组清空。受保护的 super_admin 角色行充当授权写锁，保证并发修改最后一名有效超级管理员时的检查串行执行。删除角色、用户或菜单会物理移除相应绑定。删除前需先移除所有子节点。
- super_admin 通过内置角色和真实按钮绑定获得管理权限，不依赖用户 ID。禁止改写其菜单集合，禁止禁用或删除内置角色、变更内置编码。初始 admin 获得各查询和新增用户权限。user 初始仅可使用登录后的个人接口。管理员新增用户后按需分配角色，公开注册自动绑定 user。
- 本期将授权、编辑已有用户、密码重置、角色及菜单写入限制为同时具备按钮和 super_admin 身份。即使普通角色被分配这些按钮也不能提升自身权限。调整内置菜单时请保留管理入口和授权按钮，删除或禁用这些节点会影响超级管理员。需要恢复初始按钮时先检查现有授权，再手工修复 SQL。

## 操作审计

管理端 POST、PUT、DELETE、PATCH 自动审计，普通 GET 跳过。个人资料与个人密码变更显式开启。登录走独立日志。@OperationLog 可覆盖 `enabled`、`module`、`action`，默认名称来自 @Tag 和 @Operation，缺失时取 Controller 类名和方法名。

请求摘要保留 HTTP 方法、匹配路由模板和白名单内通过绑定的正数编号。可用 `recordRequest = false` 停用。开启 `recordResponse` 时只附加业务码或 HTTP 状态。来源地址取 Servlet 对端地址，应用不读取客户端转发头，代理部署需要由可信前端统一处理。审计保留追踪号并按数据库长度限制截断字段。

日志使用独立事务。业务抛异常或返回非成功结果时记录失败，持久化异常只记录异常类型并保留原业务结果。鉴权拒绝和绑定错误发生在 Controller 调用前，由请求日志记录状态和 TraceId。当前审计写入遵循尽力记录策略，包括敏感管理操作。

## 权限资源检查

开发、测试默认启用 `miledock.permission-check.enabled`，其他环境可按需开启。检查从 MVC 注册映射获取路径和 HTTP 方法，按 Sa-Token 实际规则读取类级与方法级注解，使用 `miledock.permit` 核对公开接口。管理端缺少权限声明、公开配置含糊或管理端使用会绕过必需按钮的组合声明时，启动检查失败。实际请求仍由 Sa-Token 执行鉴权。

对照模块权限常量、Controller 的权限引用和 `sys_menu.permission` 中未逻辑删除的资源。缺失、重复、格式错误和未使用常量分别报告。多接口复用同一权限是正常行为。数据库中未被 Controller 引用的标识列为待确认，可由前端或其他功能使用。

遇到缺失资源时，先核对父菜单及手工按钮种子，再审阅补丁。资源检查只读，不创建按钮或调整 `sys_user_role`、`sys_role_menu`。开发人员按需手工执行评审过的 SQL。当前种子数据使用的标识和授权关系无需迁移。

## 接口清单

分页参数通过查询字符串传递，GET/DELETE 的编号同样使用查询参数。其余请求对象传 JSON。先登录获取 token，调用 get-permission-info 和 get-menu-tree。管理员通过 simple-list 和 menu/tree 获取编号，再依次调用 assign-role-menu、assign-user-role。修改后继续使用原 token 验证。

| 方法 | 路径 | 用途 | 参数 | 条件 |
|---|---|---|---|---|
| GET | `/admin-api/system/user/get` | 查询详情 | id | system:user:query |
| POST | `/admin-api/system/user/create` | 新增 | UserCreateReqVO | system:user:create |
| PUT | `/admin-api/system/user/update` | 编辑 | UserUpdateReqVO | system:user:update + super_admin |
| DELETE | `/admin-api/system/user/delete` | 删除 | id | system:user:delete + super_admin |
| PUT | `/admin-api/system/user/update-status` | 变更状态 | UserStatusReqVO | system:user:update-status + super_admin |
| GET | `/admin-api/system/user/page` | 分页查询 | UserPageReqVO | system:user:query |
| PUT | `/admin-api/system/user/reset-password` | 重置密码 | UserResetReqVO | system:user:reset-password + super_admin |
| GET | `/admin-api/system/role/get` | 查询详情 | id | system:role:query |
| POST | `/admin-api/system/role/create` | 新增 | RoleSaveReqVO | system:role:create + super_admin |
| PUT | `/admin-api/system/role/update` | 编辑 | RoleSaveReqVO | system:role:update + super_admin |
| DELETE | `/admin-api/system/role/delete` | 删除 | id | system:role:delete + super_admin |
| PUT | `/admin-api/system/role/update-status` | 变更状态 | RoleStatusReqVO | system:role:update-status + super_admin |
| GET | `/admin-api/system/role/page` | 分页查询 | RolePageReqVO | system:role:query |
| GET | `/admin-api/system/role/simple-list` | 有效角色列表 | — | system:role:query |
| GET | `/admin-api/system/menu/get` | 查询详情 | id | system:menu:query |
| POST | `/admin-api/system/menu/create` | 新增 | MenuSaveReqVO | system:menu:create + super_admin |
| PUT | `/admin-api/system/menu/update` | 编辑 | MenuSaveReqVO | system:menu:update + super_admin |
| DELETE | `/admin-api/system/menu/delete` | 删除 | id | system:menu:delete + super_admin |
| PUT | `/admin-api/system/menu/update-status` | 变更状态 | MenuStatusReqVO | system:menu:update-status + super_admin |
| GET | `/admin-api/system/menu/tree` | 完整菜单树 | — | system:menu:query |
| GET | `/admin-api/system/permission/list-user-roles` | 查询用户角色 | userId | system:permission:query |
| POST | `/admin-api/system/permission/assign-user-role` | 分配角色 | UserRoleReqVO | system:permission:assign-user-role + super_admin |
| GET | `/admin-api/system/permission/list-role-menus` | 查询角色菜单 | roleId | system:permission:query |
| POST | `/admin-api/system/permission/assign-role-menu` | 分配菜单 | RoleMenuReqVO | system:permission:assign-role-menu + super_admin |
| GET | `/admin-api/system/permission/get-user-permissions` | 查询有效角色与权限 | userId | system:permission:query |
| GET | `/admin-api/system/permission/get-user-menu-tree` | 查询用户菜单 | userId | system:permission:query |
| GET | `/admin-api/system/login-log/page` | 查询登录日志 | PageParam | system:login-log:query |
| GET | `/admin-api/system/operation-log/page` | 查询操作日志 | PageParam | system:operation-log:query |
| GET | `/admin-api/auth/app/page` | 查询应用列表 | PageParam | auth:app:query |
| GET | `/admin-api/auth/app/get` | 查询应用详情 | id | auth:app:query |
| POST | `/admin-api/auth/app/create` | 注册应用 | AppCreateReqVO | auth:app:create + super_admin |
| PUT | `/admin-api/auth/app/update` | 修改应用资料 | AppUpdateReqVO | auth:app:update + super_admin |
| PUT | `/admin-api/auth/app/update-status` | 启停应用 | AppStatusReqVO | auth:app:update-status + super_admin |
| GET | `/admin-api/auth/app/login-policies` | 查询应用登录策略 | appId | auth:app:query |
| PUT | `/admin-api/auth/app/login-policy` | 配置应用登录策略 | AppLoginPolicyReqVO | auth:app:update-login-policy + super_admin |
| GET | `/client-api/user/profile/get` | 本人资料 | — | 登录 |
| PUT | `/client-api/user/profile/update` | 修改资料 | ProfileUpdateReqVO | 登录 |
| PUT | `/client-api/user/profile/update-password` | 修改密码 | PasswordUpdateReqVO | 登录 |
| POST | `/client-api/auth/register` | 注册 | RegisterReqVO | 公开 |
| POST | `/client-api/auth/login` | 登录 | LoginReqVO（appCode 可选） | 公开 |
| POST | `/client-api/auth/refresh` | 续签 | RefreshTokenReqVO（appCode 可选） | 刷新令牌 |
| POST | `/client-api/auth/logout` | 退出 | — | 登录 |
| GET | `/client-api/auth/get-login-status` | 登录状态 | — | 公开 |
| GET | `/client-api/auth/get-user-info` | 当前用户 | — | 登录 |
| GET | `/client-api/auth/get-permission-info` | 有效角色及权限 | — | 登录 |
| GET | `/client-api/auth/get-menu-tree` | 可访问菜单 | — | 登录 |
