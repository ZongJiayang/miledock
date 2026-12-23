# 开发约定

- Java 25，UTF-8，四空格。类用大驼峰，变量和方法用小驼峰，常量全大写下划线，包名小写。公开类型与关键方法写中文 JavaDoc，DO 字段逐一标注中文含义。
- 包边界见 [架构](architecture.md)。构造器注入，优先 @RequiredArgsConstructor。使用 MapStruct 映射明确的字段，禁止返回账号 DO。状态用 CommonStatusEnum，时间用 OffsetDateTime 和 ISO 8601。生日用 LocalDate。
- HTTP 入口按功能组织。例 UserController、UserCreateReqVO、UserUpdateReqVO、UserPageReqVO、UserRespVO、UserRespDTO、UserDO、UserMapper、UserConvert。使用 @Tag、@Operation、@Parameter、@Schema，入参 @Valid。GET 用查询参数，POST/PUT 传 JSON。分页 pageNo 从 1 开始，pageSize 默认 20，上限 100。
- 响应为 code、msg、data。成功为 0。全局错误码同 HTTP 状态。业务错误 1xxxx 用户、2xxxx 系统、3xxxx 认证，通常 HTTP 400。用 ServiceExceptionUtil.require 或 exception 抛出安全提示，数据库约束冲突返回 409。内部异常返回 500，凭 X-Trace-Id 排查，日志禁止记录原始请求体、令牌、凭据或连接密码。
- 简单增删改查用 MyBatis-Plus。复杂联表、递归和批量 SQL 用 Mapper XML，参数使用 #{}。排序固定或用白名单，禁用字符串拼接。手写查询显式排除 deleted。事务在 Service 公开方法上声明，避免自调用依赖新事务。失败审计使用独立事务。
- Redis 业务键遵守 miledock:模块:用途:标识。登录限流用 miledock:auth:login-fail:{account}，15 分钟过期。Sa-Token 使用 miledock-token:login: 前缀。业务访问封装进本模块 dal.redis，RedisTemplate 使用 JsonNode 并通过 opsForValue().set(key, node, duration) 指定有效期。禁止启用不受限的多态反序列化。
- 每次增加管理 API 同步添加按钮、权限注解、操作日志和未授权测试。开发、测试、生产分开配置。运行命令见 [README](../README.md)。
