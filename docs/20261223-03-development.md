# 开发约定

- Java 25，UTF-8，四空格。类用大驼峰，变量和方法用小驼峰，常量全大写下划线，包名小写。公开类型与关键方法写中文 JavaDoc，DO 字段逐一标注中文含义。
- Java 生产代码和测试代码统一禁止使用 `var`。局部变量、增强 for 循环和 try-with-resources 写明类型，Lambda 参数使用显式类型或省略类型。
- 包边界见 [架构](20261223-02-architecture.md)。构造器注入，优先 @RequiredArgsConstructor。使用 MapStruct 映射明确的字段，禁止返回账号 DO。状态用 CommonStatusEnum，时间用 OffsetDateTime 和 ISO 8601。生日用 LocalDate。
- HTTP 入口按功能组织。例 UserController、UserCreateReqVO、UserUpdateReqVO、UserPageReqVO、UserRespVO、UserRespDTO、UserDO、UserMapper、UserConvert。使用 @Tag、@Operation、@Schema，保留 @Valid 等校验。复杂参数保留 @Parameter，分页对象用 @ParameterObject。- 仅允许 GET、POST：查询用 GET，写操作统一用 POST；路径不使用 `{}` 变量；POST 参数封装为单个 ReqVO，GET 参数超过 3 个时封装为查询对象。详见 [开发规则](../AGENTS.md)。分页 pageNo 从 1 开始，pageSize 默认 20，上限 100。Controller 使用明确的 Service 变量名和 CommonResult.success 静态导入。
- 响应为 code、msg、data。成功为 0。全局错误码同 HTTP 状态。业务错误 1xxxx 用户、2xxxx 系统、3xxxx 认证，通常 HTTP 400。用 ServiceExceptionUtil.require 或 exception 抛出安全提示，数据库约束冲突返回 409。内部异常返回 500，凭 X-Trace-Id 排查，日志禁止记录原始请求体、令牌、凭据或连接密码。
- 简单增删改查用 MyBatis-Plus。复杂联表、递归和批量 SQL 用 Mapper XML，参数使用 #{}。排序固定或用白名单，禁用字符串拼接。手写查询显式排除 deleted。事务在 Service 公开方法上声明，避免自调用依赖新事务。失败审计使用独立事务。
- Redis 业务键遵守 miledock:模块:用途:标识。登录限流用 miledock:auth:login-fail:{account}，15 分钟过期。Sa-Token 使用 miledock-token:login: 前缀。业务访问封装进本模块 dal.redis，RedisTemplate 使用 JsonNode 并通过 opsForValue().set(key, node, duration) 指定有效期。禁止启用不受限的多态反序列化。
- 将权限常量放到实际拥有业务能力的模块的 `constant.permission` 下，类名为 `<资源>Permissions`。权限值采用小写 `模块:资源:操作`，操作如 `query`、`create`、`update-status`、`reset-password`。已发布的标识按兼容契约维护。
- 新增管理 API 用 @SaCheckPermission 引用常量，评估授权变更、内置角色、核心权限资源及账号凭据操作是否还需要 @SaCheckRole。保持已有角色限制，修改前确认授权影响。同步维护手工按钮 SQL 和未授权测试，检查角色授权范围。
- 管理端写操作默认审计，特殊 GET 或用户端审计以 @OperationLog 显式开启。精确的排除用 `enabled = false`。开发、测试、生产分开配置。检查方式见 [认证与权限](20261223-04-rbac.md#权限资源检查)，运行命令见 [README](../README.md)。
