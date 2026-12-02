# FufuLinks

面向独立博客的公共友链库。站长提交申请，管理员人工审核，博客通过统一的 REST API 读取已发布友链。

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

## API

公开接口及投稿格式见 [OpenAPI 契约](docs/openapi.yaml)。公开列表按友链 ID 倒序，可用分类短名筛选。响应的 `nextCursor` 可传入下一页请求，直到其值为 `null`。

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
  "categories": ["independent-blog"]
}
```

提交审核前请先建好所选分类。审核通过时，申请状态、正式友链、分类关联与审核记录一起提交。审核失败可以修正请求后重试，已处理的申请会返回 `409`。
