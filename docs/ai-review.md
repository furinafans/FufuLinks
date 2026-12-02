# AI 友链审核

Spring Boot 保存申请、领取任务、应用审核结论并发布友链。申请提交成功后立即返回待审核回执。独立 AI 服务只接收任务 ID、申请 ID、站点 URL 和抽样预算。管理台通过「AI 初审中」「AI 初审存疑」筛选申请，可查看最近十次 AI 任务、人工处理当前申请，或对存疑申请重新发起审核。

## 启用影子审核

生产使用 `deploy/compose.yaml` 时默认关闭 AI 审核。启用前，将部署用的数据库参数及镜像标签保存在 `deploy/.env`，从仓库根目录的 [配置示例](../.env.example) 取 AI 参数写入仓库根目录的 `.env`。镜像标签需要包含本次发布的后端、前端和 AI 服务镜像。

| 参数 | 影子审核配置 |
| --- | --- |
| `FUFULINKS_AI_ENABLED` | `true` |
| `FUFULINKS_AI_AUTO_APPROVE` | `false` |
| `FUFULINKS_AI_INTERNAL_TOKEN` | 至少 32 个字符的随机令牌，仅允许 ASCII 字母、数字、`._~-` |
| `FUFULINKS_AI_PROVIDER` | 通用 OpenAI 兼容接口使用 `openai-compatible`，DeepSeek 可使用 `deepseek` |
| `FUFULINKS_AI_API_BASE_URL` | 供应商的 HTTPS API 基址，包含其 API 路径前缀 |
| `FUFULINKS_AI_API_PROXY` | 可选。审核服务可访问的 HTTP 或 HTTPS 代理，仅用于连接模型 API |
| `FUFULINKS_AI_MODEL` / `FUFULINKS_AI_API_KEY` | 支持结构化工具调用的模型和密钥 |
| `FUFULINKS_AI_BLOCKED_HOSTS` | 逗号分隔的域名，含子域也会被拦截。默认 `furina.blog` |
| `FUFULINKS_AI_BLOCKED_CIDRS` | 补充部署平台的公网入口或管理网段 |

在仓库根目录运行以下命令。

```sh
docker compose --env-file deploy/.env --env-file .env -f deploy/compose.yaml -f deploy/compose.ai.yaml pull
docker compose --env-file deploy/.env --env-file .env -f deploy/compose.yaml -f deploy/compose.ai.yaml up -d --wait
```

开启后会按申请顺序处理已有的待审核申请和后续申请。影子模式下，AI 通过的申请回到「待审核」并保留报告。证据不足、发现风险或重试耗尽的申请进入「AI 初审存疑」。在管理台对照人工结论检查报告后，才通过 `FUFULINKS_AI_AUTO_APPROVE=true` 开启自动放行。自动放行适用于之后完成且达到抽样要求的任务。关闭 AI 审核后，正在执行或等待重试的申请会回到人工队列，既有报告仍可查看。

## 抽样与资源限制

- 每次检查首页及最多两个同一站点的代表页面。通过条件包括至少完成两页、达到配置的抽样数、正文可读、地址安全、无审核疑点。抽样结论只覆盖已检查页面。
- 公网抓取逐次校验 DNS 与实际连接 IP，限制标准 HTTP/HTTPS 端口和同站重定向。Chromium 在仅有回环的容器中解析已抓取的 HTML，禁用页面脚本和资源请求，仅通过 Unix Socket 接收页面。
- 模型只接收有限长度的网页标题、正文和结构信号。网页数据作为不可信证据，模型只返回结构化结果。需要执行脚本才能读取正文的页面进入人工复核。
- 默认单页 15 秒、单任务 90 秒、并发 2、错误重试 1 次。任务租约过期后可以恢复，人工结论使进行中的租约失效。
- AI 开启时，申请接口在同一数据库范围内每分钟接收 30 份有效申请，可用 `FUFULINKS_AI_SUBMISSIONS_PER_MINUTE` 配置。超出时返回 HTTP 429。

## 本地验证

Python 项目依赖通过 `uv.lock` 锁定。在 `ai-service/` 使用 `uv sync --locked` 安装依赖，使用 `uv run --locked playwright install --only-shell chromium` 安装测试浏览器，再执行 `uv run --locked python -m unittest discover -s tests`。测试覆盖公网地址校验、重定向、浏览器解析和审核流程。部署时先使用影子模式比对真实模型与人工审核结论。
