# Auth 统一账号体系设计

> 实现状态见 [Auth 模块架构](auth-architecture.md#当前实现)。本页保留早期规划及存量迁移方案。首期建表以 [Auth 建表脚本](../sql/miledock_auth_schema.sql) 为准，登录标识通过 `auth_account_identity_subject` 显式授权给业务身份。
>
> 依据 `JHR-Auth-Revised14.md` 的统一账号、业务身份独立、登录不开户、关闭保留关联、最后关联解除后永久注销等约束，结合 MileDock 当前模块化单体和 PostgreSQL 规范落地。

## 1. 目标与本期边界

将“认证账号”和“业务用户”分离：Auth 以全局唯一、永不复用的 `accountId` 识别认证主体，各业务模块继续拥有自己的用户档案、业务状态和权限。一个账号可以关联多个业务身份，一个业务用户同一时间最多关联一个账号。

本期只建设四张核心表：

| 表 | 职责 |
|---|---|
| `auth_account` | 统一账号、永久注销状态及独立安全状态 |
| `auth_account_subject` | 账号与业务用户的关联、关闭和解除历史 |
| `auth_account_identity` | 用户名、手机号、邮箱、工号、第三方标识等当前登录标识 |
| `auth_account_credential` | Auth 自有的密码等长期凭据哈希 |

本期不实现 Java 代码，不迁移或删除现有数据，不修改 `sys_user/sys_account`，不改变现有注册、登录、RBAC 和 Sa-Token 行为。应用策略、Token 表、登录日志改造、SSO、状态快照、请求幂等记录和 outbox 不在本次建表范围内。

## 2. 当前现状与目标模型

当前 `user` 模块同时维护 `sys_user` 和 `sys_account`，Auth 通过 `UserApi.authenticate` 得到 `sys_user.id`，再把它用作会话和 RBAC 主体。目标模型上线后，Auth 自己完成认证账号、登录标识和凭据管理，`user` 只维护平台用户资料，`system` 继续负责角色与资源授权。

```mermaid
erDiagram
    auth_account ||--o{ auth_account_subject : contains
    auth_account ||--o{ auth_account_identity : owns
    auth_account ||--o{ auth_account_credential : owns
    sys_user ||--o{ auth_account_subject : logical_subject

    auth_account {
        bigint id PK
        varchar status
        varchar security_status
        bigint session_version
        timestamptz cancelled_time
    }
    auth_account_subject {
        bigint id PK
        bigint account_id
        varchar subject_source
        varchar subject_scope
        varchar subject_type
        varchar subject_id
        varchar status
    }
    auth_account_identity {
        bigint id PK
        bigint account_id
        varchar identity_type
        varchar identity_scope
        varchar identifier
        boolean verified
    }
    auth_account_credential {
        bigint id PK
        bigint account_id
        varchar credential_type
        varchar credential_hash
        bigint version
    }
```

图中 `sys_user` 只表示逻辑业务关联，不建立物理外键。运行时 Auth 不直接访问 `sys_user`；业务资料仍通过 `UserApi` 获取。四张新表内部也沿用项目约定，以 `account_id` 做逻辑关联并由 Service 维护一致性。

### 2.1 所有权边界

| 数据或决策 | 权威方 | Auth 的处理 |
|---|---|---|
| 账号ID、账号注销、安全冻结 | Auth | 权威存储并执行认证限制 |
| 业务用户档案与业务状态 | 各业务系统 | 只保存稳定关联键，不复制档案 |
| 身份开通、关闭、解除 | 身份所有方或被明确授权的服务 | 校验业务归属后执行，不允许普通应用越权管理 |
| 登录标识归属与核验 | Auth 与标识所有方协同 | 保存规范化标识，不能据此推断自然人关系 |
| 角色、功能权限、数据权限 | `system` 或对应业务授权系统 | 不在账号表冗余权限 |
| 密码等 Auth 自有凭据 | Auth | 只保存带算法参数的哈希 |

不得仅凭姓名、手机号或邮箱相同自动合并账号，不建设 `personId`、自然人识别或自动账号合并能力。

## 3. 表结构设计

完整字段、注释和约束见 `sql/schema.sql`；已有数据库执行 `sql/upgrade-auth-account.sql`。所有表使用 `bigint identity` 主键、`timestamptz` 时间和中文注释。

### 3.1 `auth_account` 统一账号表

| 字段 | 规则 |
|---|---|
| `id` | 全局唯一且永不复用的 `accountId`，不承载业务含义 |
| `status` | `ACTIVE`：账号存在；`CANCELLED`：永久注销，不可恢复 |
| `security_status` | `NORMAL` 或 `FROZEN`，独立于所有业务身份状态 |
| `locked_until` | 可选的全局临时锁定截止时间，不是账号有效期 |
| `session_version` | 从 1 开始；注销、安全冻结、重大凭据变更时递增，供后续会话撤销使用 |
| `cancelled_time` | 注销时间；数据库检查其与账号状态一致 |
| 审计字段 | `creator/create_time/updater/update_time` |

账号不按时间过期，不设置业务停用状态。全部业务身份均为 `DISABLED` 时，账号仍为 `ACTIVE`，但不能通过这些身份认证。`CANCELLED` 是终态，不能通过开通、事件重放或修改状态恢复。

账号和关联表不使用逻辑删除：删除标记不能表达永久注销和解除历史，也可能导致账号ID或关联语义被误复用。Service 必须拒绝物理删除这两类记录。

### 3.2 `auth_account_subject` 业务身份关联表

业务身份唯一键为：

```text
subject_source + subject_scope + subject_type + subject_id
```

| 维度 | 说明与示例 |
|---|---|
| `subject_source` | 身份所有方或来源系统，如当前平台 `USER`，后续 `HIRE`、`HRMASTERDATA` |
| `subject_scope` | 租户、部署等命名空间；当前单部署使用 `DEFAULT` |
| `subject_type` | 当前平台用户用 `PLATFORM_USER`，后续可使用 `CANDIDATE`、`OPERATOR` |
| `subject_id` | 来源系统稳定且不可误复用的用户主键；当前平台使用 `sys_user.id` 的字符串形式 |

状态只有 `ACTIVE`、`DISABLED`、`UNBOUND`。`status_time` 记录最近状态变更时间。每次解除后重新开通都插入新记录，原 `UNBOUND` 记录不得恢复。

部分唯一索引 `uk_auth_account_subject_current` 只对 `ACTIVE/DISABLED` 生效，因此关闭仍占用业务用户关联，解除后的历史记录不占用唯一性。`idx_auth_account_subject_account` 支持按账号查询当前身份和历史。

### 3.3 `auth_account_identity` 登录标识表

登录标识唯一键为：

```text
identity_type + identity_scope + identifier
```

| 字段 | 规则 |
|---|---|
| `identity_type` | `USERNAME`、`PHONE`、`EMAIL`、`EMPLOYEE_CODE`、`OPEN_ID` 等 |
| `identity_scope` | 全局用户名、手机号、邮箱使用 `GLOBAL`；工号按业务命名空间隔离；第三方标识使用渠道及应用范围 |
| `identifier` | 规范化后的标识本身，不能保存密码、验证码或 Token |
| `verified/verified_time` | 记录归属是否核验及最近核验时间；数据库要求已核验标识必须有核验时间 |

规范化由 Service 按类型处理，不用数据库表达式隐式改变存量语义：现有用户名继续精确、区分大小写匹配；邮箱去首尾空白并转小写；手机号采用含国际区号的规范形式；第三方ID保持渠道原值。更换规范化规则必须单独评审和迁移。

该表保存当前有效绑定，不使用逻辑删除。释放标识时物理删除记录，唯一索引随之释放；手机号回收后必须重新核验归属，不能继承原业务身份、权限或凭据。单个身份解除时不盲目删除账号级共享标识；账号注销或明确确认无其他合法用途时才释放。

### 3.4 `auth_account_credential` 认证凭据表

每个账号的每种 `credential_type` 只保留一条当前记录，由 `uk_auth_account_credential_type` 保证。密码哈希保存在 `credential_hash`，沿用当前带随机盐、算法和迭代参数的 PBKDF2 格式即可兼容迁移；后续算法升级只改变哈希编码和验证策略，不改变账号模型。

- 更换或重置时更新原记录，`version` 递增并刷新 `changed_time`，不保留旧密码哈希。
- `DISABLED` 只停用该类凭据，不改变业务身份状态；全局冻结仍由账号安全状态表达。
- 账号注销且凭据不再有任何合法用途时物理删除记录。
- 飞书、PS 等外部委托凭据仍由来源系统维护；短信和邮箱 OTP 使用独立短期存储，不进入此表。
- 任何日志、异常和接口响应都不得输出原始密码或完整凭据哈希。

## 4. 生命周期与关键流程

### 4.1 开通 `openSubject`

1. 校验调用方是否为该 `subject_source` 的身份所有方或明确授权管理方，并校验四维业务身份键。
2. 按四维键查询未解除关联：`ACTIVE` 直接返回原 `accountId`；`DISABLED` 在同一账号事务中恢复为 `ACTIVE`，但不恢复旧 Token。
3. 没有未解除关联时，只有业务提供了可验证的历史关联或明确可信关系，才可复用仍为 `ACTIVE` 的原账号；否则创建新账号。已注销账号绝不复用。
4. 插入新的 `ACTIVE` 关联。若并发请求触发当前关联唯一冲突，回滚本次插入后重新查询并幂等返回，不吞掉其他数据库异常。
5. 登录标识和凭据按请求中的明确授权单独绑定，不因开户自动复制其他业务系统资料。

登录、验票和刷新永远不开户；查询不到关联时认证失败。重复开通的幂等依据是四维业务身份键，后续跨服务请求级幂等和事件去重由独立请求记录机制补充。

### 4.2 关闭 `closeSubject`

- 先锁定账号，再将当前 `ACTIVE` 关联改为 `DISABLED`；重复关闭幂等返回。
- 保留账号、关联、必要登录标识和凭据，账号仍为 `ACTIVE`。
- 仅撤销该业务身份对应的 Token 族，不能误伤同账号其他有效身份。
- 再次调用开通可恢复该关联，但业务启用不能解除全局安全冻结或临时锁定。

### 4.3 解除关联 `unbindSubject`

1. 锁定账号，把当前 `ACTIVE/DISABLED` 关联改为 `UNBOUND` 并刷新 `status_time`，旧关联不可恢复。
2. 仅撤销该身份相关 Token；检查是否仍有其他 `ACTIVE/DISABLED` 关联。
3. 仍有其他关联时保留账号及共享标识、凭据，由明确授权操作决定后续换绑或释放。
4. 最后一条未解除关联消失时，同一事务将账号更新为 `CANCELLED`，写入 `cancelled_time` 并递增 `session_version`，随后撤销全部会话。
5. 账号注销后释放登录标识并销毁自有凭据，保留账号最小记录及必要的业务身份解除历史。重新开户生成新关联；原账号已注销时必须生成新 `accountId`。

账号开通、关闭、解除和最后关联注销统一按账号维度串行化。已有账号使用 `SELECT ... FOR UPDATE` 锁账号行，再修改关联；新账号并发开户依赖唯一索引冲突重试。禁止只靠“先查询再插入”应用代码保证唯一性。

## 5. 认证与授权边界

后续登录链路的统一顺序为：认证渠道核验凭据 → 解析可信业务用户 → 查询既有业务关联 → 校验账号、关联、安全状态和应用资格 → 签发会话。账号体系只回答“账号是谁、当前业务身份是否可用”，不替代应用准入和业务授权。

- `accountId` 是认证主体；`subject_id` 是业务系统用户ID，两者不得混用。
- 共享账号不代表不同业务身份共享认证资格或业务权限。
- 普通验票不重新验证密码、不执行业务开户、不自动绑定登录标识。
- 对外认证失败信息不区分账号不存在、凭据错误和身份不可用，避免泄露账号存在性。
- 业务系统只能管理自身身份，不得通过账号管理接口覆盖安全冻结或操作其他来源的身份。

## 6. 模块与代码落点（后续实现）

后续代码只放在 Auth 模块，沿用现有三层架构：

```text
com.miledock.module.auth
├── api.account                 # 面向其他业务模块的 AccountApi、DTO 与 ApiImpl
├── controller.admin.account    # 确有管理页面需求时再增加，不提前创建空接口
├── service.account             # AccountService / AccountServiceImpl，承载事务和状态机
├── service.identity            # 登录标识绑定、换绑、释放
├── service.credential          # 凭据核验、更换、停用、销毁
├── dal.dataobject              # 四个 DO
├── dal.mapper                  # 四个 Mapper，复杂查询使用 XML
└── enums                       # 账号、身份、标识、凭据及安全状态枚举
```

其他模块通过 `AccountApi` 使用账号能力，不直接访问四张表或 Auth 内部 Service。当前 `auth → user` 方向保持不变，现有公开注册仍由 Auth 编排，不能让 `user` 反向依赖 Auth 形成循环依赖。跨模块只传 DTO，不暴露 DO。

现有 `system` 的 RBAC 仍按 `sys_user.id` 工作。切换认证主体时，应由 Auth 会话保存 `accountId` 和本次 `subjectId`，通过兼容适配向 System 提供当前平台用户ID；不能假设新账号ID永远等于用户ID，也不能让 System 直接查询账号表。

## 7. 存量迁移与兼容方案

### 7.1 迁移原则

本次升级脚本只建空表，不回填数据。正式回填必须在代码改造前单独提供带预检、对账和回滚步骤的迁移脚本，并在备份后执行。

| 现有数据 | 目标数据 |
|---|---|
| 每个有效 `sys_user` | 一个独立 `auth_account`，初始 `ACTIVE/NORMAL` |
| `sys_user.id` | `USER/DEFAULT/PLATFORM_USER/{id}` 业务身份 |
| `sys_user.status` | `ENABLED → ACTIVE`，`DISABLED → DISABLED` |
| `sys_account` 中有效 `USERNAME` | `USERNAME/GLOBAL/{identifier}`，保留现有精确匹配语义 |
| `sys_account.credential` | 原样迁移为 `PASSWORD` 的 `credential_hash`，初始版本 1 |

迁移使用新生成的账号ID，通过业务身份关联保存原用户ID，不强制 `auth_account.id = sys_user.id`。忽略已逻辑删除的旧账号，不回填明文以外不存在的数据，也不自动合并历史用户。

### 7.2 推荐切换顺序

1. **建表**：执行本次脚本，现有功能完全沿用旧链路。
2. **双写与回填**：注册、状态变更、改密同时维护新旧模型；分批回填并核对账号数、关联数、用户名唯一冲突、凭据缺失和抽样验密。
3. **只读灰度**：登录先从新模型认证，旧会话在原有效期内继续按用户ID运行；新会话同时保留账号和当前业务身份上下文。
4. **全量切换**：注册和登录以新模型为准，System 通过兼容适配获取业务用户ID，观察关闭、解除、改密和会话撤销。
5. **退役旧链路**：所有旧会话过期、对账稳定且回滚窗口结束后，再评审停止双写及删除旧字段。不得在建表阶段删除 `sys_account`。

读取切换前回滚只需停止使用空的新表；双写或灰度阶段回滚必须继续保留旧表并处理切换期间的数据差异。任何阶段都不能以注销账号、释放标识或销毁凭据作为可逆演练数据。

## 8. 安装方式

新库按现有顺序执行：

```sh
psql -h localhost -U miledock -d miledock -v ON_ERROR_STOP=1 -f sql/schema.sql -f sql/data.sql
```

已有 MileDock 或 JHR 基础库先执行已有应用升级，再执行账号核心表脚本：

```sh
psql -h localhost -U miledock -d miledock -v ON_ERROR_STOP=1 -f sql/upgrade-auth-app.sql
psql -h localhost -U miledock -d miledock -v ON_ERROR_STOP=1 -f sql/upgrade-auth-account.sql
```

脚本可重复执行，但 `IF NOT EXISTS` 不负责修正已经被人工改成不同结构的同名表。首次执行前应检查同名表定义；后续字段变更另写升级 SQL，不能依赖重复执行本脚本完成变更。

## 9. 验收清单

- 新库与已有库均能事务化建表，重复执行不产生重复索引或报错。
- 同一四维业务身份可分别验证：首次开通、重复开通、关闭后恢复、解除后重新开通。
- 同一业务用户不能同时存在两条 `ACTIVE` 或一 `ACTIVE` 一 `DISABLED` 的关联；`UNBOUND` 历史不阻塞新关联。
- 一个账号可关联多个不同业务用户；关闭或解除一个身份不改变其他身份状态。
- 最后关联解除后账号为 `CANCELLED` 且写入注销时间；已注销账号不能恢复或复用。
- 全部身份关闭但尚未解除时账号仍为 `ACTIVE`，所有关闭身份均不可认证。
- 全局冻结、临时锁定与业务身份关闭互不相同，业务开通不能解除安全限制。
- 同一类型和命名空间的登录标识不可重复，释放后可重新绑定；不同类型或命名空间可按规则共存。
- 每类凭据只有当前记录，改密递增版本，注销后不保留无合法用途的标识和凭据哈希。
- 并发开通与最后关联解除不会产生误注销、失效账号复活或重复当前关联。
- 现有注册、登录、RBAC 和旧 Token 在仅建表阶段完全不受影响。
