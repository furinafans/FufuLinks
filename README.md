# FufuLinks

面向独立博客的公共友链库。站长提交申请，管理员人工审核，博客通过统一的 REST API 读取已发布友链。

后端使用 JDK 25、Spring Boot 和 MySQL，前端使用 Next.js 和 TypeScript。

## FFLink 协议

FFLink 是 Firefly Links 的缩写，名称和字段设计源自 XiaYe（CuteLeaf）开发的 Firefly（流萤）Astro 博客模板的友链配置格式。 [Firefly 上游仓库](https://github.com/CuteLeaf/Firefly)

FFLink 定义了独立于数据库与博客框架的友链格式。 [FFLink JSON Schema](schema/fflink.schema.json)

```json
{
  "title": "Furinafans",
  "imgurl": "https://furinafans.com/avatar.png",
  "desc": "技术与二次元的交汇之地",
  "siteurl": "https://furinafans.com",
  "tags": ["technology", "acg"]
}
```

`tags` 可以省略。FufuLinks 实例通过 `GET /api/v1/categories` 提供可选标签，格式为 `[{ "code": "technology", "name": "技术" }]`。投稿时后端校验网址、空白字符串和标签编码。标签编码区分大小写，由管理员维护。

## 本机启动

需要 JDK 25、Maven 和正在运行的本机 MySQL。本机已用 MySQL 8.0.43 验证。服务默认监听 `127.0.0.1:8080`。

1. 将根目录的 `.env.example` 复制为 `.env.local`，填入 `FUFULINKS_LOCAL_DB_USERNAME` 和 `FUFULINKS_LOCAL_DB_PASSWORD`。已有本地文件可将数据库变量的 `FUFULINKS_DB_` 前缀改为 `FUFULINKS_LOCAL_DB_`。
2. `local` profile 默认连接 `127.0.0.1:3306/fufulinks`，可通过 `FUFULINKS_LOCAL_DB_URL` 修改。账号需要能创建该库，或能在先建好的库中执行 Flyway 迁移和读写。
3. 首次启动设置 `FUFULINKS_ADMIN_USERNAME` 和 `FUFULINKS_ADMIN_PASSWORD`。密码至少 12 个字符，UTF-8 编码后最多 72 字节。初始化后管理员密码以 BCrypt 哈希存入 MySQL，修改启动变量不会覆盖现有账号。

在 TRAE 中用 Spring Boot Dashboard 启动 FufuLinks，或在「运行和调试」选择 `Spring Boot-FufuLinksApplication<fufulinks>`。启动项会读取根目录的 `.env.local` 并使用 `local` profile。也可在终端运行以下命令。

```powershell
mvn -f backend/pom.xml package
.\start-local.ps1
```

打开 [健康检查](http://127.0.0.1:8080/actuator/health) 和 [公开友链列表](http://127.0.0.1:8080/api/v1/links)。使用 `.\start-local.ps1 -Background` 可以后台运行，输出的进程 ID 可用于停止该实例。日志位于 `backend/target/fufulinks-stdout.log` 和 `backend/target/fufulinks-stderr.log`。

如端口被占用，可在 `.env.local` 里添加 `FUFULINKS_PORT=8081`。示例 JDBC 参数只适用于本机回环连接。后台登录会话保存在当前进程内，重启后需要重新登录。

### 本机前端

前端需要 Node.js 20.9 或更高版本和 pnpm。启动后端后，在 `frontend/` 中运行：

```powershell
pnpm install --frozen-lockfile
pnpm dev
```

在 TRAE 中打开仓库根目录后，打开 `frontend/package.json`，从「NPM 脚本」运行其中的 `dev`。也可通过「运行任务」选择 `FufuLinks: 前端 dev`，任务会从 `frontend/` 启动 Next.js。工作区会在资源管理器和 NPM 脚本扫描中排除 `.next` 构建目录。容器使用其中的 `standalone/server.js` 启动生产服务。

前端默认使用本机 `http://127.0.0.1:8080`。如果调整了后端端口，将 `frontend/.env.example` 复制为 `frontend/.env.local` 并修改 `FUFULINKS_API_URL`。

- [友链目录](http://127.0.0.1:3000/) 可按标签浏览和分页。
- [友链快照](http://127.0.0.1:3000/snapshot) 可查完整公共库并复制 Firefly 配置。
- [FFLink API 文档](https://furina.blog/docs) 提供 Firefly 接入、接口参数和分页示例。
- [提交申请](http://127.0.0.1:3000/apply) 会返回申请编号，供人工审核。
- [管理台](http://127.0.0.1:3000/admin) 使用后端管理员账户，可审核申请、创建和维护标签、下架友链。

运行 `pnpm build` 后，也可用 `pnpm start` 启动构建产物。Next.js 在服务端连接后端，管理员会话使用同站 HttpOnly Cookie。

## 生产部署

`main` 分支的 GitHub Actions 构建前后端镜像并发布到 GHCR。两个镜像共用 `sha-<提交 SHA>` 标签，服务器可按同一版本更新。

1. 将 `deploy/compose.yaml` 和 `deploy/.env.example` 放到服务器的 FufuLinks 部署目录。将 `.env.example` 复制为 `.env`，填写镜像标签、生产 JDBC 地址和账号。后端镜像启用 `prod` profile，读取部署用的 `FUFULINKS_DB_*` 设置，通过现有 `mysql_default` 网络和 TLS 连接生产 MySQL。
2. 在部署目录的 `secrets/` 下创建 `db_password` 和 `admin_password` 文件，分别提供数据库密码和初始管理员密码。两个文件应仅允许容器的后端用户（UID 10001）读取。数据库账号需要拥有 FufuLinks 库的迁移和读写权限。
3. 在部署目录运行 `docker compose pull`，再运行 `docker compose up -d --wait`。后端和前端各有独立的容器健康检查。
4. 为 `furina.blog` 和 `links.furina.blog` 准备覆盖两个域名的源站证书并放到 `deploy/nginx.conf` 指定的路径。将配置加入 Nginx，运行 `nginx -t` 后重载。两个域名经 Cloudflare 代理到 Nginx，SSL/TLS 模式使用完全（严格）。

AI 审核默认关闭。通过「管理台 → AI 设置」保存模型参数和启用状态。部署审核容器及验证影子审核的步骤见 [AI 友链审核](docs/ai-review.md)。

## API

公开接口及投稿格式见 [OpenAPI 契约](docs/openapi.yaml)。`GET /api/v1/links` 的响应体是 `FFLink[]`，可以直接保存为 JSON。列表按友链 ID 倒序，`limit` 默认为 20、最大为 100。`category` 查询参数匹配 `tags` 中的任一标签编码。

还有下一页时，响应带有 `X-Next-Cursor`，将该值放入下次请求的 `cursor` 并沿用原筛选条件。最后一页省略该响应头。

| 方法 | 路径 | 行为 |
| --- | --- | --- |
| GET | `/api/v1/links` | 分页读取已发布友链 |
| GET | `/api/v1/links/{id}` | 读取已发布友链详情 |
| GET | `/api/v1/categories` | 读取标签定义 |
| GET | `/api/v1/stats` | 读取已发布友链数量 |
| POST | `/api/v1/applications` | 提交申请并获得待审核回执，可选填联系邮箱 `email` |

联系邮箱格式须有效，最多 254 个字符。空值按未填写保存，申请邮箱仅用于申请记录。

### 友链分发

- **动态订阅**通过公开 API 读取当前已发布的 FFLink。获取完整目录时按 `X-Next-Cursor` 翻页。
- **静态快照**在网页点击「查询全部友链」后读取所有分页，同一浏览器每 30 秒可发起一次完整查询。成功的结果存于浏览器的 IndexedDB，分页失败时保留上次结果。勾选要保留的站点，再导出并复制配置即可。

静态快照在浏览器里生成 Firefly 的 `friendsConfig` 声明。导出保留 FFLink 字段，缺省的 `tags` 使用空数组，并补上 `weight: 0` 与 `enabled: true`。复制后替换 Firefly 的 `src/config/friendsConfig.ts` 中对应的声明。

### 管理接口

`POST /api/v1/admin/login` 接收 `username` 和 `password`，返回 `token` 和 `expiresIn`。后续管理操作携带 `Authorization: Bearer <token>`。

| 方法 | 路径 | 行为 |
| --- | --- | --- |
| GET | `/api/v1/admin/applications` | 按 `status`、`limit` 和 `cursor` 查询申请，默认显示待审核 |
| GET | `/api/v1/admin/links` | 按 `limit` 和 `cursor` 读取已发布友链及管理 ID |
| GET | `/api/v1/admin/ai-settings` | 读取审核开关、当前模型及模型配置列表 |
| PATCH | `/api/v1/admin/ai-settings` | 切换当前模型或设置审核开关 |
| POST | `/api/v1/admin/ai-settings/models` | 新增模型配置 |
| PATCH | `/api/v1/admin/ai-settings/models/{id}` | 修改指定模型配置 |
| DELETE | `/api/v1/admin/ai-settings/models/{id}` | 删除指定模型配置 |
| POST | `/api/v1/admin/ai-settings/test` | 测试模型草稿的连通性和结构化输出 |
| GET | `/api/v1/admin/applications/{id}/ai-review` | 读取申请最近的 AI 审核任务和报告 |
| POST | `/api/v1/admin/applications/{id}/ai-review` | 重新发起存疑申请的 AI 审核 |
| POST | `/api/v1/admin/links` | 提交 FFLink 字段，可选填联系邮箱 `email`，直接发布并返回新友链 ID |
| POST | `/api/v1/admin/applications/{id}/decision` | 提交 `APPROVE` 或 `REJECT`，可附审核备注，通过时可分配标签 |
| POST | `/api/v1/admin/categories` | 用 `slug` 和 `name` 创建标签 |
| PATCH | `/api/v1/admin/categories/{slug}` | 修改标签 `name` |
| POST | `/api/v1/admin/links/{id}/withdraw` | 下架已发布友链 |
| POST | `/api/v1/admin/logout` | 结束当前登录会话 |

管理员手动录入的邮箱也校验格式和 254 字符上限，仅保存于新增操作记录。

审核请求示例：

```json
{
  "decision": "APPROVE",
  "note": "审核通过",
  "categories": ["technology"]
}
```

审核通过时，未指定 `categories` 会沿用申请中选择的标签。显式提供空数组会按无标签发布。申请状态、正式友链、标签关联与审核记录在同一事务提交。审核失败可以修正请求后重试，已处理的申请会返回 `409`。

## 开源协议

FufuLinks 采用 MIT 开源协议。 [LICENSE](LICENSE)
