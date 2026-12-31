# 模块化单体

根 POM 继承 Spring Boot Parent，统一版本和注解处理器。两个中间聚合项目只组织代码。server 扫描 com.miledock 并打包为唯一的可执行 JAR。

```mermaid
flowchart TD
  server --> auth
  server --> system
  server --> user
  auth --> system
  auth --> user
  system --> user
  user --> mybatis
  user --> satoken
  user --> knife4j
  user --> log
  mybatis --> common
  satoken --> redis
  satoken --> web
  log --> web
  knife4j --> web
  web --> common
```

| 组件 | 责任 |
|---|---|
| common | 响应、错误码、分页、状态及 CurrentUser 契约 |
| web | MVC、CORS、异常和请求追踪 |
| mybatis | BaseDO、BaseMapperX、PostgreSQL 分页与操作人填充 |
| redis | 字符串键、固定 JSON 树值和 Lettuce 连接 |
| satoken | Redis 会话、登录上下文、路径拦截、注解鉴权 |
| knife4j | OpenAPI 文档及令牌请求头 |
| log | MVC 操作自动审计、显式覆盖注解与存储接口 |
| user | 身份、凭据、个人资料和账号状态 |
| system | 菜单、角色、授权关系、StpInterface、权限资源检查和操作日志 |
| auth | 注册、认证、应用登记、应用范围校验、会话、初始管理员入口和登录日志 |

## 开发一个业务模块

1. 在 miledock-modules 下新建 miledock-module-业务名，继承中间 POM。在中间 POM 聚合、根 dependencyManagement 管理版本，在 server 引用。只依赖需要的技术模块与下游 API 所在模块。
2. 在 com.miledock.module.业务名 下按功能建 controller.admin 或 controller.client、同级 vo、service.功能、dal.dataobject、dal.mapper、dal.redis、convert.功能、enums。接口与 ServiceImpl 同包，Mapper XML 在 src/main/resources/mapper。
3. Controller 做校验与授权，Service 管事务和业务规则，Mapper 负责查询和持久化。提供跨模块调用时建立 api.功能、其下 dto 和同包 ApiImpl。调用链为 Service → 目标 Api → ApiImpl → 目标 Service，禁止跨界操作 DO、Mapper 或表。
4. 反向通知采用同步事件。例如 user 发布 UserChanging，system 监听并在原事务内检查超级管理员、清理绑定。框架通过 CurrentUser 和 OperationHandler 接口获得当前用户和日志存储能力。
5. 在所属模块 `constant.permission` 定义权限标识，用原生 Sa-Token 注解引用。按最小权限补充手工按钮 SQL、接口说明和回归测试，执行根目录验证命令。检查新增依赖不会成环。

## 鉴权与审计链路

业务路由拦截器建立登录约束，独立的 Sa-Token 注解拦截器执行类和方法的声明。System 的 StpInterface 通过 UserApi 验证有效身份，再使用自身 Mapper 读取角色或菜单授权。Redis 保存会话和登录限流计数。开发环境的权限扫描读取 MVC 映射和 `sys_menu`，结果用于校验配置。

Auth 的应用范围检查位于登录和方法鉴权之间。`system` 是内置应用，令牌按服务端绑定的路由隔离。 [Auth 模块架构](20261224-01-auth-architecture.md)

日志切面在 MVC 完成鉴权和参数绑定后包围 Controller 调用，从 OpenAPI 注解取得审计名称。系统模块通过 OperationHandler 接收摘要并独立提交日志事务。业务错误响应与 Controller 异常均计为失败。

## 后续规划

miledock-module-space 个人空间、miledock-module-app 应用与版本、miledock-module-market 工具集、miledock-module-share 分享与访问控制、miledock-module-statistics 统计、miledock-module-open 开放 API、miledock-module-cloud 云数据、miledock-module-mcp 工具接入。miledock-storage 负责文件存储。前端位于仓库根目录 `mileweb/`，纯静态独立运行，通过 Nginx 同源代理或 CORS 对接后端。预留 /open-api/**。本期不创建这些模块。
