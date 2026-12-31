# MileDock

面向个人 HTML 工具平台的 Java 后端。当前交付统一账号、个人资料、角色、菜单、按钮权限、会话与审计。业务以模块化单体运行，只有一个可执行 JAR。

## 环境与构建

| 组件 | 版本 |
|---|---|
| JDK / Maven | 25 LTS / 3.9.9 |
| Spring Boot / MVC | 4.1.4 / 7.0.12 |
| MyBatis-Plus / HikariCP / PostgreSQL JDBC | 3.5.19 / 7.0.2 / 42.7.15 |
| PostgreSQL | 16+，实测 16.16 |
| Redis | Compose 使用 7.4，实测 8.12.2。请勿使用不支持 KEEPTTL 的 Redis 5 |
| Spring Data Redis / Lettuce | 4.1.4 / 7.5.2.RELEASE |
| Sa-Token | 1.46.0，Boot 4 Starter、Redis Template、Jackson 3 插件 |
| Knife4j / Springdoc | 5.0.0 Boot 4 Starter / 3.3.0 |
| Jackson / Hibernate Validator | 3.1.9 / 9.1.6.Final |
| MapStruct / Lombok / binding | 1.6.3 / 1.18.48 / 0.2.0 |
| Logback / JUnit Jupiter | 1.5.38 / 6.0.3 |

版本依据见 [Boot 发布目录](https://repo.maven.apache.org/maven2/org/springframework/boot/spring-boot-starter-parent/4.1.4/)、[MyBatis-Plus 安装文档](https://baomidou.com/getting-started/install/)、[Sa-Token Boot 4](https://repo.maven.apache.org/maven2/cn/dev33/sa-token-spring-boot4-starter/1.46.0/) 和 [Knife4j Boot 4](https://repo.maven.apache.org/maven2/com/github/xiaoymin/knife4j-openapi3-boot4-spring-boot-starter/5.0.0/)。用 `mvn dependency:tree` 查看实际解析结果。

```text
pom.xml                       父 POM、聚合、依赖和构建插件
miledock-framework/           common web mybatis redis satoken knife4j log
miledock-modules/             user system auth
miledock-server/              应用入口、配置、测试
mileweb/                      纯静态前端原型（独立运行，不参与 Maven 聚合）
sql/                          schema.sql、data.sql 和 Auth 应用升级脚本
deploy/                       Compose、Dockerfile、.env.example
docs/                         架构、数据字典、开发约定和接口权限表
```

## 本地运行

命令从仓库根目录执行。确保 JAVA_HOME 和 Maven 的 Java 都指向 JDK 25。首次构建需要访问 Maven Central。

```sh
java -version
mvn -v
mvn clean verify
```

### 1. 准备 PostgreSQL 和 Redis

安装 Docker Compose v2 后复制 `deploy/.env.example` 为 `deploy/.env`，为 DB_PASSWORD、REDIS_PASSWORD 设置不同的随机值，测试另填 TEST_DB_PASSWORD。不要提交 .env。以下命令启动开发依赖并手工执行脚本。

```sh
docker compose -f deploy/docker-compose.yml up -d --wait postgres redis
docker compose -f deploy/docker-compose.yml exec -T postgres psql -U miledock -d miledock -v ON_ERROR_STOP=1 -f /sql/schema.sql -f /sql/data.sql
```

使用已有 PostgreSQL 时请先创建独立的 miledock 库和用户，执行 `psql -h localhost -U miledock -d miledock -v ON_ERROR_STOP=1 -f sql/schema.sql -f sql/data.sql`。使用独立 Redis 时确保网络可达且设置访问密码。应用不会自动运行 SQL。脚本重复执行不会产生重复种子数据，但会补回已移除的内置授权。线上有定制权限时先审查 data.sql。

已有 MileDock 基础库时，可以单独手工执行以下 Auth 安装及升级脚本。脚本创建或升级 `auth_app`、补齐登录日志表、登记内置应用 `system`，并为内置超级管理员补充应用管理权限。已执行 JHR 的 `auth_app` 表结构时也使用同一个脚本。

```sh
psql -h localhost -U miledock -d miledock -v ON_ERROR_STOP=1 -f sql/upgrade-auth-app.sql
```

#### 启用私有 HTML 应用

在已有 `public.app_application` 的数据库中执行增量脚本。之前启用过 HTML 上传的环境也需执行新版脚本，以补充应用关联、图标和资源包字段。重复执行会保留现有应用和文件。

```sh
psql -h localhost -U miledock -d miledock -v ON_ERROR_STOP=1 -f sql/app_html_postgresql.sql
```

登录后，在「我的应用」中点击应用名称，从详情上传 HTML、文件夹或 ZIP。「我的空间」会显示当前账号的应用图标，替换文件保留原图标。

创建应用时，可选择内置图标并设置背景颜色，也可上传图片。应用名称、描述和图标随卡片保存在当前账号，并用于「我的空间」中关联的应用。升级后，已关联网页、函数或数据服务的应用会出现在列表中。仅存在于旧版浏览器本地存储的卡片需要重新创建。

单文件可上传 UTF-8 编码的 `.html` 或 `.htm`。文件夹和 ZIP 以根目录的 `index.html` 为入口，ZIP 也可包含一层外层目录。入口可使用相对路径链接包内 CSS、JS 和图片。请上传已构建的静态网页，确保脚本入口可直接运行，模块依赖已打包。沙箱不访问外部网络。应用包最多 40 个文件，上传及解压后的内容最大 1 MiB。

首次打开时，浏览器将 HTML 和包内资源按账号缓存在 IndexedDB。刷新后仍需登录并读取应用列表。打开时如果缓存版本一致，会直接使用本地资源。重新上传后，下次打开会下载新版。清除站点数据或浏览器存储不可用时，也会重新下载。

#### 启用 JavaScript 函数调试

在已有的应用数据库中先执行 `sql/app_html_postgresql.sql`，再执行 `sql/app_function_postgresql.sql`。在有 Linux 容器能力的 Docker 执行机上构建运行镜像。如果用于多人环境，执行机应独立部署，主服务由内网访问，不向互联网公开执行端口，也不挂载 Docker 套接字到主服务或函数容器。

```sh
docker build -t miledock/function-runtime:local deploy/function-runtime
node deploy/function-runtime/server.mjs
```

启动执行服务前，在环境变量中设置 `MILEDOCK_FUNCTION_RUNTIME_TOKEN`（至少 32 个随机字符）。执行服务默认监听 `127.0.0.1:8095`。主服务使用同一个内部令牌，并将 `MILEDOCK_FUNCTION_RUNTIME_URL` 设为 `http://127.0.0.1:8095/run`。如果两者分开部署，请通过内网 HTTPS 地址连接，配置执行服务的监听地址并限制端口访问范围。常规 Docker Compose 主服务也可以使用这两个变量连接已部署的执行服务。

登录后打开应用详情的「后端服务」，创建函数。在编辑器内定义 `async function handler(event)`，保存后输入一个 JSON 对象并测试。源码上限 32 KiB，参数上限 16 KiB，结果上限 64 KiB。草稿只有应用所有者可读写和测试，本阶段没有发布入口。

#### 启用应用后端数据服务

在已有应用数据库中先执行 `sql/app_html_postgresql.sql`，再执行 `sql/app_data_postgresql.sql`。脚本创建虚拟表、业务记录、类型化索引、声明式接口及发布快照表，可重复执行。

登录后打开应用详情的「后端服务」，切换到「数据表」「接口配置」「数据预览」子模块。数据表通过导入 JSON Schema 创建或更新，支持字段与标量索引定义、TEST/PROD 数据量查看和清空 TEST 数据。接口配置支持五种操作（批量新增、分页查询、更新、删除、统计汇总），草稿可在 TEST 环境调试，发布后生成不可变版本快照，可查看发布历史、回滚或禁用。

HTML 应用在隔离沙箱中运行时由外层注入 `window.MileDock.invoke(endpointCode, data)`，调用通过 `postMessage` 桥接代理到 `/clientApi/appData/invoke`，服务端固定使用 PROD 环境并按用户、应用、接口状态及发布快照校验。本地工具预览不启用数据桥接。

需要用 AI 生成配置时，打开应用详情的「AI 连接」，复制生成规则并附上业务描述。将生成的 JSON 粘贴到同一页，数据表和接口草稿会在同一事务中导入。可以引用本应用已有数据表，同名同定义可重复导入。导入后在「后端服务」测试接口，再按需发布。

### 2. 配置管理员和服务

本地 JVM 不读取 Compose 的 .env。在 IDEA 运行配置或当前终端注入环境变量。开发默认连接 localhost:5432/miledock 和 localhost:6379。

| 变量 | 说明 |
|---|---|
| DB_URL、DB_USER、DB_PASSWORD | JDBC URL、数据库用户（开发默认 miledock）、密码 |
| REDIS_HOST、REDIS_PORT、REDIS_PASSWORD | Redis 主机、端口和密码 |
| MILEDOCK_BOOTSTRAP_USERNAME | 首次管理员用户名，默认 root，3 至 64 个字母、数字、点、下划线或短横线 |
| MILEDOCK_BOOTSTRAP_PASSWORD | 首次初始化用随机强密码，12 至 128 字符。不传则不创建 |
| SPRING_PROFILES_ACTIVE | 本地 dev，生产 prod，测试 test |
| CORS_ORIGINS | 允许的完整来源，多个用逗号分隔 |
| SERVER_PORT、SESSION_TIMEOUT | 服务端口和会话秒数，默认 8080 和 86400 |
| MILEDOCK_AUTH_VERIFY_SERVICE_TOKEN | 网关验票共享凭据；留空时 `/open-api/auth/verifyToken` 一律拒绝，仅做密码登录可不配 |
| MILEDOCK_AUTH_OTP_*、MILEDOCK_AUTH_LARK_*、MILEDOCK_AUTH_TUJI_* | 验证码与第三方登录的服务端凭据，按需配置，留空即不启用对应渠道 |

上述可选变量都写成 `${...:}`，未设置时为空字符串，不会阻断启动；只有 `DB_URL`、`DB_USER`、`DB_PASSWORD`、`REDIS_HOST`、`REDIS_PASSWORD` 是必填。本地开发最简单的方式是在 `miledock-server/` 下放一个不被 Git 跟踪的 `application-local.yml`，并启动时指定 `--spring.profiles.active=dev,local`，把本机开发用的值写在里面；或在 IDEA 运行配置的 Environment variables 中填写。部署时在 `deploy/.env` 中填写，Compose 会透传至 server 容器。 secrets 不要写入仓库文件。

首次启动前设置管理员变量，在开放注册前完成初始化。仅在无有效超级管理员时创建新身份和绑定。已有同名普通账号会使初始化失败，换一个未注册的账号。验证成功后移除初始化密码并重启。重复启动不会重置管理员密码。

**IDEA** 打开根 pom.xml 作为 Maven 项目，Project SDK、Maven Runner 选 JDK 25，启用注解处理，在 server 模块运行 `com.miledock.server.MileDockApplication`。

**命令行** 打包后直接运行，或先安装内部依赖再用 Maven 启动。

```sh
java -jar miledock-server/target/miledock-server-1.0.0-SNAPSHOT.jar
```

```sh
mvn install -DskipTests
mvn -pl miledock-server spring-boot:run
```

**容器** 先在根目录完成 Maven 打包和手工 SQL 初始化，再设置 deploy/.env 中的初始管理员变量。执行以下命令。生产请切换 prod 并在反向代理启用 HTTPS。移除初始密码后重新创建后端容器。

```sh
docker compose -f deploy/docker-compose.yml --profile app up -d --build server
```

前端 `mileweb/` 使用 Vue 和 Vite。在 `mileweb/` 执行 `npm ci` 和 `npm run dev`，默认由 Vite 将 `/clientApi/` 代理到 `http://localhost:8080`。本地后端地址变更时可设置 `MILEDOCK_API`。使用 Compose 的 `web` 服务前，先在 `mileweb/` 执行 `npm run build` 生成 `dist/`，再启动 `web` 并访问 http://localhost:8081。

前端使用统一认证中心的密码登录、身份查询、续签和退出接口。登录使用已开通的账号，游客仍使用本地会话。应用中心的个人应用与桌面标签目前保存在浏览器，认证应用管理接口由具备权限的管理端使用。

### 3. 登录调试

启用 `dev` 或 `local` 配置即可查看接口文档。若页面能打开但接口列表为空，先检查 `/v3/api-docs` 是否返回 OpenAPI JSON，并核对启动时启用的配置。

访问 [Knife4j](http://localhost:8080/doc.html)，在默认文档中调用 POST /clientApi/auth/login，JSON 字段为 username 和 password，可选 appCode，省略时使用内置应用 MILEDOCK。复制返回的 data.token，在全局参数或授权框设置请求头 `miledock-token`，值直接填令牌，不加 Bearer。调用 GET /clientApi/auth/getUserInfo 和 GET /admin-api/system/user/page 测试授权。超级管理员可通过应用管理接口登记后续应用。退出调用 POST /clientApi/auth/logout。生产关闭文档与静态资源。

- [OpenAPI JSON](http://localhost:8080/v3/api-docs)
- [系统管理接口和权限](docs/20261223-04-rbac.md#接口清单) · [Auth 应用管理接口](docs/20261224-01-auth-architecture.md#管理接口)
- [架构与扩展](docs/20261223-02-architecture.md) · [数据字典](docs/20261223-01-database.md) · [开发约定](docs/20261223-03-development.md)

## 集成测试

普通 `mvn clean verify` 运行密码、操作审计和权限扫描测试。真实集成测试需启用 integration 开关，连接本机独立的 miledock_test 和测试 Redis。不要将端口映射到开发服务。Compose 读取 deploy/.env，Maven 进程另须设置同值的 TEST_DB_PASSWORD。

```sh
docker compose -f deploy/docker-compose.yml --profile test up -d test-pg test-redis
docker compose -f deploy/docker-compose.yml exec -T test-pg pg_isready -U postgres -d miledock_test
mvn clean verify -Dintegration=true
```

默认 TEST_PG_PORT=55472，TEST_DB_USER=postgres，TEST_REDIS_PORT=56382，Redis DB 14，可配置 TEST_REDIS_PASSWORD。测试为每轮创建随机 schema，重复装载两轮 SQL，使用随机账号、密码和随机 HTTP 端口。不会清库或清空缓存。专用测试库中保留 schema 便于排错，Compose 测试容器使用临时存储。报告在 miledock-server/target/surefire-reports。

## 常见问题

- **不支持发行版本 25**。检查 mvn -v，IDEA 项目 SDK 和 Maven 运行 JDK 需要分别设置。
- **表不存在**。确认 DB_URL 的库名和 schema，再手工顺序执行两份脚本。
- **登录 500**。用响应头 X-Trace-Id 定位日志，核对 Redis 版本、端口、密码和网络。
- **401 / 403**。先检查请求头和会话有效期，再查角色、菜单祖先状态和按钮权限。敏感管理写操作还要求 super_admin。
- **文档 404**。核对启用的 profile。生产默认关闭，开发默认开启。
- **Compose 密码变更不生效**。PostgreSQL 只在首次初始化数据目录时设置密码。使用数据库命令修改现有用户密码，并同步环境配置，保留数据卷。
