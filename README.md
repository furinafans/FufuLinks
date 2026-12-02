# FufuLinks

面向独立博客的公共友链库。站长提交申请，管理员人工审核，博客通过统一的 REST API 读取已发布友链。

## FFLink 协议

FFLink（Firefly Links）是一种与数据库和博客框架独立的友链格式。完整定义见 [JSON Schema](schema/fflink.schema.json)。

```json
{
  "name": "Furinafans",
  "url": "https://furinafans.com",
  "avatar": "https://furinafans.com/avatar.png",
  "description": "技术与二次元的交汇之地",
  "category": "technology"
}
```

`category` 可以省略。FufuLinks 实例通过 `GET /api/v1/categories` 提供可选分类，格式为 `[{ "code": "technology", "name": "技术" }]`。投稿和分发共用 FFLink。投稿时后端会进一步校验网址、空白字符串和分类编码。

## 本机启动

需要 JDK 25、Maven 和正在运行的本机 MySQL。本机已用 MySQL 8.0.43 验证。服务默认监听 `127.0.0.1:8080`。

1. 将 `.env.example` 复制为 `.env.local`，填入 MySQL 账号和密码。值从等号后开始按原样读取。
2. 默认连接 `127.0.0.1:3306/fufulinks`。账号需要能创建该库，或能在先建好的库中执行 Flyway 迁移和读写。
3. 首次启动设置 `FUFULINKS_ADMIN_USERNAME` 和 `FUFULINKS_ADMIN_PASSWORD`。密码至少 12 个字符，UTF-8 编码后最多 72 字节。初始化后管理员密码以 BCrypt 哈希存入 MySQL，修改启动变量不会覆盖现有账号。

```powershell
mvn -f backend/pom.xml package
.\start-local.ps1
```

打开 [健康检查](http://127.0.0.1:8080/actuator/health) 和 [公开友链列表](http://127.0.0.1:8080/api/v1/links)。使用 `.\start-local.ps1 -Background` 可以后台运行，输出的进程 ID 可用于停止该实例。日志位于 `backend/target/fufulinks-stdout.log` 和 `backend/target/fufulinks-stderr.log`。

如端口被占用，可在 `.env.local` 里添加 `FUFULINKS_PORT=8081`。示例 JDBC 参数只适用于本机回环连接。后台登录会话保存在当前进程内，重启后需要重新登录。

### 本机前端

启动后端后，在 `frontend/` 中运行：

```powershell
pnpm install --frozen-lockfile
pnpm dev
```

前端默认使用本机 `http://127.0.0.1:8080`。如果调整了后端端口，将 `frontend/.env.example` 复制为 `frontend/.env.local` 并修改 `FUFULINKS_API_URL`。

- [友链目录](http://127.0.0.1:3000/) 可按分类浏览和分页。
- [提交申请](http://127.0.0.1:3000/apply) 会返回申请编号，供人工审核。
- [管理台](http://127.0.0.1:3000/admin) 使用后端管理员账户，可审核申请、创建和维护分类、下架友链。

运行 `pnpm build` 后，也可用 `pnpm start` 启动构建产物。Next.js 在服务端连接后端，管理员会话使用同站 HttpOnly Cookie。

## API

公开接口及投稿格式见 [OpenAPI 契约](docs/openapi.yaml)。`GET /api/v1/links` 的响应体是 `FFLink[]`，可以直接保存为 JSON。列表按友链 ID 倒序，`limit` 默认为 20、最大为 100。可用 `category` 按公开分类编码筛选。

还有下一页时，响应带有 `X-Next-Cursor`，将该值放入下次请求的 `cursor` 并沿用原筛选条件。最后一页省略该响应头。内部存在多个分类的友链会公开编码排序后的第一项，公开筛选也使用这一项。

| 方法 | 路径 | 行为 |
| --- | --- | --- |
| GET | `/api/v1/links` | 分页读取已发布友链 |
| GET | `/api/v1/links/{id}` | 读取已发布友链详情 |
| GET | `/api/v1/categories` | 读取分类定义 |
| GET | `/api/v1/stats` | 读取已发布友链数量 |
| POST | `/api/v1/applications` | 提交申请并获得待审核回执 |

### 管理接口

`POST /api/v1/admin/login` 接收 `username` 和 `password`，返回 `token` 和 `expiresIn`。后续管理操作携带 `Authorization: Bearer <token>`。

| 方法 | 路径 | 行为 |
| --- | --- | --- |
| GET | `/api/v1/admin/applications` | 按 `status`、`limit` 和 `cursor` 查询申请，默认显示待审核 |
| GET | `/api/v1/admin/links` | 按 `limit` 和 `cursor` 读取已发布友链及管理 ID |
| POST | `/api/v1/admin/applications/{id}/decision` | 提交 `APPROVE` 或 `REJECT`，可附审核备注，通过时可分配分类 |
| POST | `/api/v1/admin/categories` | 用 `slug` 和 `name` 创建分类 |
| PATCH | `/api/v1/admin/categories/{slug}` | 修改分类 `name` |
| POST | `/api/v1/admin/links/{id}/withdraw` | 下架已发布友链 |
| POST | `/api/v1/admin/logout` | 结束当前登录会话 |

审核请求示例：

```json
{
  "decision": "APPROVE",
  "note": "审核通过",
  "categories": ["technology"]
}
```

审核通过时，未指定 `categories` 会沿用申请中选择的分类。显式提供空数组会按无分类发布。申请状态、正式友链、分类关联与审核记录在同一事务提交。审核失败可以修正请求后重试，已处理的申请会返回 `409`。
