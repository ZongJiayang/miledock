# MileDock 米乐智能体工作台

MileDock 是一个 Java 25 / Spring Boot 4 分层单体。当前提供管理员登录、退出和业务用户资料的创建、查询、禁用。包、文件和复用入口见 [项目指南](PROJECT_GUIDE.md)。

## 本地启动

准备 JDK 25、Maven 3.9+、PostgreSQL 和 Redis。创建应用数据库与所属账号，并单独创建测试库。下面以本机 PostgreSQL 5432 和 Redis 6379 为例：

```bash
export DB_URL=jdbc:postgresql://localhost:5432/miledock
export DB_USERNAME=miledock
export DB_PASSWORD='替换为数据库密码'
export REDIS_URL=redis://localhost:6379/0
export ADMIN_USERNAME=admin
export ADMIN_PASSWORD='替换为管理员密码'

export TEST_DB_URL=jdbc:postgresql://localhost:5432/miledock_test
export TEST_DB_USERNAME="$DB_USERNAME"
export TEST_DB_PASSWORD="$DB_PASSWORD"
export TEST_REDIS_URL=redis://localhost:6379/15

./mvnw clean verify
java -jar miledock-app/target/miledock-app-0.1.0-SNAPSHOT.jar
```

如果工作区没有 Wrapper，使用 `mvn clean verify`。测试在专用库执行 Flyway 迁移和真实 HTTP 写入。测试 Redis 应使用独立实例或独立逻辑库。默认监听 `127.0.0.1:8080`，可通过 `SERVER_ADDRESS`、`SERVER_PORT` 修改。向本机以外提供服务时使用 HTTPS。

### 连接宝塔开发环境

从仓库根目录运行已打包的应用，激活 `local`。PostgreSQL 默认连接 `106.54.198.155:35432/personal`（账号 `postgres`），Redis 默认连接同一主机的 `26739` 端口、逻辑库 0。将 `PG_PASSWORD`、`REDIS_PASSWORD` 写入环境变量或根目录的 `.env`（每行一个 `键=值`）。管理员密码沿用 `ADMIN_PASSWORD`。

```bash
export ADMIN_PASSWORD='替换为管理员密码'
java -jar miledock-app/target/miledock-app-0.1.0-SNAPSHOT.jar --spring.profiles.active=local
```

可用 `PG_HOST`、`PG_PORT`、`PG_DB`、`PG_USERNAME` 和 `REDIS_HOST`、`REDIS_PORT`、`REDIS_DATABASE` 覆盖连接目标。启动会对目标库执行 Flyway 迁移。测试使用独立的 `test` 配置。

## 调用接口

向 `POST /api/v1/auth/login` 提交 JSON，取响应的 `token`。例如本地开发可以用 jq 生成请求：

```bash
TOKEN=$(jq -n '{username:env.ADMIN_USERNAME,password:env.ADMIN_PASSWORD}' |
  curl -fsS -H 'Content-Type: application/json' --data-binary @- \
    http://127.0.0.1:8080/api/v1/auth/login | jq -er .token)
curl -i -H "miledock-token: $TOKEN" -H 'Content-Type: application/json' \
  -d '{"username":"alice","displayName":"米乐"}' http://127.0.0.1:8080/api/v1/users
# 用创建响应的 Location 替换下面的用户地址
curl -H "miledock-token: $TOKEN" http://127.0.0.1:8080/api/v1/users/USER_ID
curl -X POST -H "miledock-token: $TOKEN" http://127.0.0.1:8080/api/v1/users/USER_ID/disable
curl -X POST -H "miledock-token: $TOKEN" http://127.0.0.1:8080/api/v1/auth/logout
```

管理员凭证由环境配置提供。Redis 保存 Sa-Token 会话，令牌通过请求头传递，有效期一小时。用户管理接口要求 ADMIN 角色。业务 User 与登录身份独立。

## 数据库与升级

Flyway 在启动时执行 `db/migration/V1__create_user.sql` 并校验历史。后续表结构变更新增 V2、V3 等脚本。MyBatis-Plus 的主键查询与 Mapper XML 中的唯一键冲突处理、乐观锁更新共用同一个仓储。

从旧版 H2 切换时，先停写、备份 H2 文件。首次部署使用空 PostgreSQL 库，Flyway 建表后在对外开放服务前导入数据。用 H2 Shell 连入备份副本，执行下面的导出语句：

```sql
CALL CSVWRITE('/absolute/path/users.csv',
              'SELECT id, username, display_name, status, version FROM md_user');
```

在目标库的 psql 中执行以下命令。保留原 UUID 和版本号，并与源库核对总数、各状态数量后再切流。切流前可回到原 H2 副本，避免两个库同时接收写请求。

```sql
\copy md_user (id, username, display_name, status, version) FROM '/absolute/path/users.csv' WITH (FORMAT csv, HEADER true)
SELECT status, count(*) FROM md_user GROUP BY status;
```

Spring Cache 已配置 Redis 缓存管理器，默认 TTL 为五分钟。用户详情直接读 PostgreSQL，以便禁用状态立即可见。基础设施模块引入 Spring AI ChatClient，模型供应商和调用用例随产品需求配置。
