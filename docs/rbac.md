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

- SaInterceptor 默认保护业务路径。StpInterface 实现每次从 PostgreSQL 读取当前有效身份、角色和权限。Redis 只保留会话和登录计数，权限不写 Token，不缓存权限查询结果。MyBatis 一级缓存限定语句范围。授权变更提交后的下一次请求立即按新结果检查，已在执行的请求不会被中断。
- 禁用父级会使整个子树的权限失效。visible 只决定菜单展示。不可见目录或未授权目录下的已授权可见菜单会提升到根。完整管理树含按钮和禁用项。排序按 sort、id 升序。
- 授权请求整体替换，自动去重，空数组清空。受保护的 super_admin 角色行充当授权写锁，保证并发修改最后一名有效超级管理员时的检查串行执行。删除角色、用户或菜单会物理移除相应绑定。删除前需先移除所有子节点。
- super_admin 通过内置角色和真实按钮绑定获得管理权限，不依赖用户 ID。禁止改写其菜单集合，禁止禁用或删除内置角色、变更内置编码。初始 admin 获得各查询和新增用户权限。user 初始仅可使用登录后的个人接口。管理员新增用户后按需分配角色，公开注册自动绑定 user。
- 本期将授权、编辑已有用户、密码重置、角色及菜单写入限制为同时具备按钮和 super_admin 身份。即使普通角色被分配这些按钮也不能提升自身权限。调整内置菜单时请保留管理入口和授权按钮，删除或禁用这些节点会影响超级管理员。需要恢复初始按钮时先检查现有授权，再手工修复 SQL。
- 登录日志和操作日志使用独立事务。请求摘要只保存方法和路由，登录账号仅保留首字符。管理写操作和个人资料、密码变更通过注解采集。拦截器在到达 Controller 前拒绝的请求仅记录请求日志。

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
| GET | `/client-api/user/profile/get` | 本人资料 | — | 登录 |
| PUT | `/client-api/user/profile/update` | 修改资料 | ProfileUpdateReqVO | 登录 |
| PUT | `/client-api/user/profile/update-password` | 修改密码 | PasswordUpdateReqVO | 登录 |
| POST | `/client-api/auth/register` | 注册 | RegisterReqVO | 公开 |
| POST | `/client-api/auth/login` | 登录 | LoginReqVO | 公开 |
| POST | `/client-api/auth/logout` | 退出 | — | 登录 |
| GET | `/client-api/auth/get-login-status` | 登录状态 | — | 公开 |
| GET | `/client-api/auth/get-user-info` | 当前用户 | — | 登录 |
| GET | `/client-api/auth/get-permission-info` | 有效角色及权限 | — | 登录 |
| GET | `/client-api/auth/get-menu-tree` | 可访问菜单 | — | 登录 |
