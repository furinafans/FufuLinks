# AI 友链审核

Spring Boot 保存申请、领取任务、应用审核结论并发布友链。申请提交成功后立即返回待审核回执。独立 AI 服务通过鉴权的内部请求接收站点 URL、任务标识、抽样预算和模型配置。管理台通过「AI 初审中」「AI 初审存疑」筛选申请，可查看最近十次 AI 任务、人工处理当前申请，或对存疑申请重新发起审核。

## 管理台配置

在「管理台 → AI 设置」可以新增、修改和删除模型配置。每条配置有自己的名称、模型供应商、API 基址、模型名称和 API Key。点击「设为当前」可切换审核使用的模型，再按需勾选「启用 AI 审核」。DeepSeek 的基址为 `https://api.deepseek.com`，模型可选支持结构化输出的 `deepseek-flash`。其他供应商可选择「OpenAI 兼容接口」，填写可公开访问的 HTTPS 基址。基址可包含 `/v1` 等前缀。

新增或修改时，点击「测试连通性」可在保存前验证当前表单和模型的结构化输出。修改已有配置且供应商和基址未变时，API Key 留空可使用该配置保存的密钥。测试只向模型发送固定提示。

配置保存在 MySQL 中，API Key 加密存储，管理台只显示是否已设置。修改供应商或基址时，请填入对应的新密钥，也可以清除旧密钥。清除当前模型的密钥前，请关闭审核或切换模型。切换后，在途任务会舍弃旧模型的结果，并用新模型处理。删除当前模型会关闭 AI 审核，待处理申请交回人工审核。

已有的数据库单模型配置会自动迁移为当前模型，保留其加密密钥和审核开关状态。仍在使用旧环境变量的部署需要在管理台录入模型配置。

加密密钥与 MySQL 数据分开保存。Docker 部署应和数据库一起备份 `ai_settings_keys` 卷。本地默认使用当前工作目录下的 `.fufulinks/ai-settings.key`；如果使用多个后端实例，应为它们挂载同一份密钥文件。恢复数据库时需要恢复相应的密钥文件，或在管理台重新录入 API Key。

## 部署审核服务

基础 Compose 以人工审核启动。使用审核容器时，将数据库参数及镜像标签放在 `deploy/.env`，将审核服务基础设施参数放在 `deploy/ai.env`。镜像标签需包含同一次发布的后端、前端和 AI 服务镜像。服务器自动部署也以部署目录中是否存在 `ai.env` 为准，存在时一并更新两个审核容器。

| 参数 | 部署设置 |
| --- | --- |
| `FUFULINKS_AI_AUTO_APPROVE` | 默认 `false`，启用影子审核 |
| `FUFULINKS_AI_INTERNAL_TOKEN` | 至少 32 个字符的随机令牌，仅允许 ASCII 字母、数字、`._~-` |
| `FUFULINKS_AI_API_PROXY` | 可选，仅供 DeepSeek 和 OpenAI 的官方 API 使用。其他模型网关经公网地址校验后直连 |
| `FUFULINKS_AI_BLOCKED_HOSTS` | 逗号分隔的域名，含子域也会被拦截。默认 `furina.blog` |
| `FUFULINKS_AI_BLOCKED_CIDRS` | 补充部署平台的公网入口或管理网段 |

在仓库根目录运行以下命令。

```sh
docker compose --env-file deploy/.env --env-file deploy/ai.env -f deploy/compose.yaml -f deploy/compose.ai.yaml pull
docker compose --env-file deploy/.env --env-file deploy/ai.env -f deploy/compose.yaml -f deploy/compose.ai.yaml up -d --wait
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
