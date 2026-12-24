# 数据库设计

PostgreSQL 16+，手工顺序执行 schema.sql 和 data.sql。建表使用 IF NOT EXISTS，已有表结构变更需另写 ALTER。ID 为 bigint identity，关联由服务事务校验，无物理外键。业务实体逻辑删除，关系物理替换，日志只追加。统一账号与业务身份关联使用永久生命周期状态，不做逻辑删除；登录标识释放和无合法用途的凭据销毁采用物理删除。时间映射 OffsetDateTime，生日 LocalDate，金额预留 numeric，扩展属性按需 jsonb。

```mermaid
erDiagram
 sys_user ||--o{ sys_account : owns
 sys_user ||--o| sys_user_profile : has
 sys_user ||--o{ sys_user_role : binds
 sys_role ||--o{ sys_user_role : includes
 sys_role ||--o{ sys_role_menu : grants
 sys_menu ||--o{ sys_role_menu : receives
 sys_menu o|--o{ sys_menu : parent
 sys_user o|--o{ sys_login_log : login
 sys_user o|--o{ sys_operation_log : operation
 auth_account ||--o{ auth_account_subject : contains
 auth_account ||--o{ auth_account_identity : owns
 auth_account ||--o{ auth_account_credential : owns
 sys_user ||--o{ auth_account_subject : logical_subject
```

## sys_user 用户

字段 | 类型 | 说明
---|---|---
`id` | bigint 必填 | 主键
`code` | varchar(36) 必填 | 稳定业务标识
`nickname` | varchar(64) 必填 | 昵称
`avatar` | varchar(512) | 头像
`status` | varchar(16) 必填 | 状态
`remark` | varchar(500) | 备注
`last_login_ip` | varchar(64) | 最近登录地址
`last_login_time` | timestamptz | 最近登录时间
`creator` | bigint | 创建人
`create_time` | timestamptz 必填 | 创建时间
`updater` | bigint | 修改人
`update_time` | timestamptz 必填 | 更新时间
`deleted` | boolean 必填 | 逻辑删除

## sys_account 账号

字段 | 类型 | 说明
---|---|---
`id` | bigint 必填 | 主键
`user_id` | bigint 必填 | 所属用户
`account_type` | varchar(20) 必填 | 账号类型
`identifier` | varchar(128) 必填 | 账号标识
`credential` | varchar(256) 必填 | 加盐密码哈希
`status` | varchar(16) 必填 | 状态
`verified` | boolean 必填 | 已验证
`creator` | bigint | 创建人
`create_time` | timestamptz 必填 | 创建时间
`updater` | bigint | 修改人
`update_time` | timestamptz 必填 | 更新时间
`deleted` | boolean 必填 | 逻辑删除

## auth_account 统一认证账号

当前仅建表，运行时仍使用 `sys_user/sys_account`。设计规则见 [Auth 统一账号体系](auth-account-architecture.md)。

字段 | 类型 | 说明
---|---|---
`id` | bigint 必填 | 全局唯一且永不复用的认证账号ID
`status` | varchar(16) 必填 | `ACTIVE` 或永久终态 `CANCELLED`
`security_status` | varchar(16) 必填 | `NORMAL` 或独立安全状态 `FROZEN`
`locked_until` | timestamptz | 全局临时锁定截止时间，不是账号有效期
`session_version` | bigint 必填 | 会话撤销版本，初始为 1
`cancelled_time` | timestamptz | 注销时间，仅 `CANCELLED` 有值
`creator` | bigint | 创建操作人，系统调用可为空
`create_time` | timestamptz 必填 | 创建时间
`updater` | bigint | 最后修改操作人，系统调用可为空
`update_time` | timestamptz 必填 | 最后修改时间

## auth_account_subject 业务身份关联

字段 | 类型 | 说明
---|---|---
`id` | bigint 必填 | 关联记录ID，重新开通生成新记录
`account_id` | bigint 必填 | 统一认证账号ID，逻辑关联
`subject_source` | varchar(64) 必填 | 身份所有方或来源系统
`subject_scope` | varchar(64) 必填 | 租户、部署等业务命名空间
`subject_type` | varchar(32) 必填 | 平台用户、操作员、候选人等身份类型
`subject_id` | varchar(128) 必填 | 来源系统稳定业务用户主键
`status` | varchar(16) 必填 | `ACTIVE`、`DISABLED` 或不可恢复的 `UNBOUND`
`status_time` | timestamptz 必填 | 最近状态变更时间
`creator` | bigint | 创建操作人，系统调用可为空
`create_time` | timestamptz 必填 | 创建时间
`updater` | bigint | 最后修改操作人，系统调用可为空
`update_time` | timestamptz 必填 | 最后修改时间

## auth_account_identity 登录标识

字段 | 类型 | 说明
---|---|---
`id` | bigint 必填 | 主键
`account_id` | bigint 必填 | 统一认证账号ID，逻辑关联
`identity_type` | varchar(32) 必填 | 用户名、手机号、邮箱、工号、第三方标识等类型
`identity_scope` | varchar(64) 必填 | 标识命名空间，全局标识使用 `GLOBAL`
`identifier` | varchar(256) 必填 | 按类型规范化后的登录标识
`verified` | boolean 必填 | 是否已核验归属
`verified_time` | timestamptz | 最近归属核验时间，已核验时必填
`creator` | bigint | 创建操作人，系统调用可为空
`create_time` | timestamptz 必填 | 创建时间
`updater` | bigint | 最后修改操作人，系统调用可为空
`update_time` | timestamptz 必填 | 最后修改时间

## auth_account_credential 认证凭据

字段 | 类型 | 说明
---|---|---
`id` | bigint 必填 | 主键
`account_id` | bigint 必填 | 统一认证账号ID，逻辑关联
`credential_type` | varchar(32) 必填 | Auth 自有凭据类型，如 `PASSWORD`
`credential_hash` | varchar(512) 必填 | 带算法参数的凭据哈希，禁止明文
`status` | varchar(16) 必填 | `ENABLED` 或 `DISABLED`
`version` | bigint 必填 | 凭据版本，更换或重置时递增
`changed_time` | timestamptz 必填 | 最近更换或重置时间
`creator` | bigint | 创建操作人，系统调用可为空
`create_time` | timestamptz 必填 | 创建时间
`updater` | bigint | 最后修改操作人，系统调用可为空
`update_time` | timestamptz 必填 | 最后修改时间

## sys_user_profile 用户资料

字段 | 类型 | 说明
---|---|---
`id` | bigint 必填 | 主键
`user_id` | bigint 必填 | 所属用户
`gender` | varchar(16) | 性别
`birthday` | date | 生日
`introduction` | varchar(500) | 简介
`website` | varchar(512) | 个人网站
`creator` | bigint | 创建人
`create_time` | timestamptz 必填 | 创建时间
`updater` | bigint | 修改人
`update_time` | timestamptz 必填 | 更新时间
`deleted` | boolean 必填 | 逻辑删除

## sys_role 角色

字段 | 类型 | 说明
---|---|---
`id` | bigint 必填 | 主键
`name` | varchar(64) 必填 | 角色名
`code` | varchar(64) 必填 | 角色编码
`sort` | integer 必填 | 排序
`status` | varchar(16) 必填 | 状态
`type` | varchar(16) 必填 | 内置或自定义
`remark` | varchar(500) | 备注
`creator` | bigint | 创建人
`create_time` | timestamptz 必填 | 创建时间
`updater` | bigint | 修改人
`update_time` | timestamptz 必填 | 更新时间
`deleted` | boolean 必填 | 逻辑删除

## sys_menu 菜单权限

字段 | 类型 | 说明
---|---|---
`id` | bigint 必填 | 主键
`parent_id` | bigint 必填 | 父节点（零为根）
`name` | varchar(64) 必填 | 名称
`type` | varchar(16) 必填 | 目录菜单或按钮
`permission` | varchar(128) | 权限标识
`path` | varchar(256) | 路由
`component` | varchar(256) | 组件
`component_name` | varchar(128) | 组件名
`icon` | varchar(128) | 图标
`sort` | integer 必填 | 排序
`visible` | boolean 必填 | 可见
`keep_alive` | boolean 必填 | 缓存页面
`status` | varchar(16) 必填 | 状态
`remark` | varchar(500) | 备注
`creator` | bigint | 创建人
`create_time` | timestamptz 必填 | 创建时间
`updater` | bigint | 修改人
`update_time` | timestamptz 必填 | 更新时间
`deleted` | boolean 必填 | 逻辑删除

## sys_user_role 用户角色

字段 | 类型 | 说明
---|---|---
`id` | bigint 必填 | 主键
`user_id` | bigint 必填 | 用户
`role_id` | bigint 必填 | 角色
`creator` | bigint | 创建人
`create_time` | timestamptz 必填 | 创建时间

## sys_role_menu 角色菜单

字段 | 类型 | 说明
---|---|---
`id` | bigint 必填 | 主键
`role_id` | bigint 必填 | 角色
`menu_id` | bigint 必填 | 菜单
`creator` | bigint | 创建人
`create_time` | timestamptz 必填 | 创建时间

## sys_login_log 登录日志

字段 | 类型 | 说明
---|---|---
`id` | bigint 必填 | 主键
`user_id` | bigint | 用户
`identifier` | varchar(128) 必填 | 脱敏账号
`login_type` | varchar(20) 必填 | 登录方式
`ip` | varchar(64) 必填 | 来源地址
`user_agent` | varchar(512) | 客户端
`success` | boolean 必填 | 成功
`reason` | varchar(64) | 失败原因
`trace_id` | varchar(36) 必填 | 链路号
`login_time` | timestamptz 必填 | 登录时间

## sys_operation_log 操作日志

字段 | 类型 | 说明
---|---|---
`id` | bigint 必填 | 主键
`user_id` | bigint | 操作人
`module` | varchar(64) 必填 | 模块
`action` | varchar(64) 必填 | 操作类型
`content` | varchar(128) 必填 | 操作内容
`method` | varchar(16) 必填 | 请求方法
`path` | varchar(512) 必填 | 请求路径
`request_info` | varchar(128) | 脱敏请求摘要
`ip` | varchar(64) 必填 | 来源地址
`success` | boolean 必填 | 成功
`duration` | bigint 必填 | 耗时毫秒
`trace_id` | varchar(36) 必填 | 链路号
`operate_time` | timestamptz 必填 | 操作时间

## 索引

主键支持详情与关联查询。唯一索引约束业务标识及关系，其他索引用于分页时间、子节点与反向授权检索。

- sys_user (code) 唯一，仅有效行
- sys_account (account_type, identifier) 唯一，仅有效行
- sys_account (user_id, account_type) 唯一，仅有效行
- sys_user_profile (user_id) 唯一，仅有效行
- sys_role (code) 唯一，仅有效行
- sys_menu (permission) 唯一，仅有效行
- sys_user_role (user_id, role_id) 唯一
- sys_role_menu (role_id, menu_id) 唯一
- sys_user (create_time) 普通
- sys_menu (parent_id, sort) 普通
- sys_user_role (role_id) 普通
- sys_role_menu (menu_id) 普通
- sys_login_log (login_time) 普通
- sys_operation_log (operate_time) 普通
