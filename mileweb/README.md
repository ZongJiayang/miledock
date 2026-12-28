# MileDock · 我的空间

面向「AI vibecoding 生成工具汇总」的个人空间平台原型。桌面入口之外，提供 iTab 式标签分组导航、AI 生成网页产品的发布/上传/预览，以及 MCP 工作台（当前为纯前端 Mock 实现）。

## 本地运行

```bash
node server.js   # http://127.0.0.1:4173
```

在 `miledock` 仓库中本目录作为独立静态前端，不参与根 POM 聚合。容器部署时由 `deploy/docker-compose.yml` 的 `web` 服务通过 Nginx 提供，默认 http://localhost:8081，并将 API 与文档路径反向代理到后端 `server:8080`。

## 平台能力

- **个人空间 / 标签应用**：参考 iTab 的分组侧边栏 + `#标签` 过滤，按「全部应用 / 我的创作 / 编程开发 / 设计创意 / 效率工具 / 学习成长」及自定义分组管理应用，卡片展示来源（`AI · MCP 发布` / `手动上传` / `社区安装`）、标签、文件数、体积。
- **应用预览**：点击卡片打开右侧预览抽屉，用 iframe `srcdoc` 渲染上传站点的 `index.html` 并内联相对路径的 CSS/JS/图片（数据存于 IndexedDB `miledock.sites.v1`）。
- **手动上传文件夹**：拖拽目录或选择多个文件，读取 HTML/CSS/JS/图片，填名称/标签/分组后保存到「我的应用」并立即预览。
- **MCP 工作台**：配置端点 `http://127.0.0.1:4173/mcp`、Bearer Token、工具清单（`list_groups` / `publish_app` / `update_app`）、JSON 配置片段与调用日志；提供「模拟 AI 通过 MCP 发布」演示完整链路。
- **别人制作的应用**：社区画廊展示 AI 生成的示例产品，支持预览与一键安装到「我的应用」。
- **原个人桌面**：时钟、搜索、8 个工具、壁纸、账号与偏好设置保持可用。

## 数据层

`js/api.js` 是唯一的数据出入口：默认对接真实后端（`/client-api/`、`/admin-api/`，请求头 `miledock-token`，Sa-Token 令牌存于 `miledock.token.v1`、刷新令牌存于 `miledock.refreshToken.v1`）；登录弹窗可切换「本地 Mock 演示」，Mock 数据存于 `localStorage`（`miledock.db.v1`）、站点文件存于 IndexedDB、令牌存于 `miledock.token.v1`，模拟 120ms 延迟与 401/400/404 响应。

真实后端下，`/api/...` 的个人空间 / 应用 / 插件等 Mock 数据仍可本地演示；认证、应用配置与登录态均走后端。也可在控制台执行 `MileApi.setAccessMode('server')` / `MileApi.setAccessMode('mock')` 切换模式，`MileApi.clearDb()` 重置本地数据。

### 主要接口

| 模块 | 接口 |
|---|---|
| 登录（真实后端） | `POST /client-api/auth/login`、`GET /client-api/auth/getUserInfo`、`POST /client-api/auth/logout`；登录弹窗选择「真实后端（Sa-Token）」时使用，用户名/密码对应后端账号 |
| 应用配置（真实后端） | `GET /admin-api/auth/app/page`、`GET /admin-api/auth/app/loginPolicies`、`POST /admin-api/auth/app/create`、`POST /admin-api/auth/app/update`、`POST /admin-api/auth/app/updateStatus`；需登录且具备相应权限（修改需 `super_admin`） |
| 鉴权（Mock） | `POST /api/auth/register\|login\|logout`、`GET /api/auth/me`、`PATCH /api/users/me` |
| 个人空间 | `GET/PATCH /api/workspace`、`POST/DELETE /api/workspace/notes\|cash`、`POST /api/workspace/stars` |
| 标签分组 | `GET/POST /api/groups`、`PATCH/DELETE /api/groups/:id` |
| 我的应用 | `GET/POST /api/apps`、`GET/PATCH/DELETE /api/apps/:code`、`POST /api/apps/upload`、资源与活动记录 |
| 社区应用 | `GET /api/community/apps`、`POST /api/community/apps/:code/install` |
| MCP | `GET /api/mcp/info`、`GET/POST /api/mcp/tokens`、`DELETE /api/mcp/tokens/:id`、`POST /api/mcp/publish`、`GET /api/mcp/calls` |

演示账号：`maker@miledock.cn` / `123456`（也可直接注册新账号）。控制台执行 `MileApi.clearDb()` 重置 Mock 数据。
