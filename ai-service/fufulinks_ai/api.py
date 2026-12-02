import asyncio
import hmac
import logging
import os
import re
import time
from contextlib import asynccontextmanager

import httpx
from fastapi import Depends, FastAPI, Header, HTTPException
from langchain_openai import ChatOpenAI

from .fetch import PublicNetwork
from .workflow import ModelResult, ReviewRequest, ReviewResult, build_workflow

LOG = logging.getLogger(__name__)
DEFAULT_SOCKET = "/run/fufulinks-browser/browser.sock"


def values(name, default=""):
    return tuple(value.strip() for value in os.environ.get(name, default).split(",") if value.strip())


def create_app():
    @asynccontextmanager
    async def lifespan(app):
        token = os.environ.get("FUFULINKS_AI_INTERNAL_TOKEN", "")
        model = os.environ.get("FUFULINKS_AI_MODEL", "").strip()
        api_key = os.environ.get("FUFULINKS_AI_API_KEY", "")
        # DeepSeek 的 Chat Completions 也使用 OpenAI 兼容协议。
        provider = os.environ.get("FUFULINKS_AI_PROVIDER", "openai-compatible").strip().lower()
        endpoint = httpx.URL(os.environ.get("FUFULINKS_AI_API_BASE_URL", ""))
        proxy_value = os.environ.get("FUFULINKS_AI_API_PROXY", "").strip()
        proxy = httpx.URL(proxy_value) if proxy_value else None
        concurrency = int(os.environ.get("FUFULINKS_AI_CONCURRENCY", "2"))
        if (not re.fullmatch(r"[A-Za-z0-9._~-]{32,256}", token) or not model or len(model) > 120 or not api_key
                or provider not in {"openai-compatible", "deepseek"} or not 1 <= concurrency <= 8 or not endpoint.host
                or endpoint.userinfo or endpoint.query or endpoint.fragment
                or (endpoint.scheme != "https"
                    and not (endpoint.scheme == "http" and endpoint.host in {"localhost", "127.0.0.1", "::1"}))):
            raise RuntimeError("AI 审核配置无效。请检查内部令牌、模型、供应商和服务地址。")
        if proxy is not None and (proxy.scheme not in {"http", "https"} or not proxy.host
                                  or proxy.path not in {"", "/"} or proxy.query or proxy.fragment):
            raise RuntimeError("AI 模型代理需要有效的 HTTP 或 HTTPS 地址。")

        net = PublicNetwork(values("FUFULINKS_AI_BLOCKED_HOSTS", "furina.blog"),
                            values("FUFULINKS_AI_BLOCKED_CIDRS"))
        socket_path = os.environ.get("FUFULINKS_AI_BROWSER_SOCKET", DEFAULT_SOCKET)
        transport = httpx.AsyncHTTPTransport(uds=socket_path, trust_env=False)
        async with (httpx.AsyncClient(transport=transport, base_url="http://browser", timeout=20) as renderer,
                    # 可选代理仅用于固定的模型 API，站点抓取依然校验实际连接目标。
                    httpx.AsyncClient(proxy=proxy_value or None, trust_env=False,
                                      follow_redirects=False, timeout=30) as provider_http):
            structured = ChatOpenAI(model=model, api_key=api_key, base_url=str(endpoint),
                                    max_retries=0, timeout=30, max_tokens=1800, http_async_client=provider_http
                                    ).with_structured_output(ModelResult, method="function_calling")
            app.state.workflow = build_workflow(net, renderer, structured)
            app.state.renderer = renderer
            app.state.token = token
            app.state.model = model
            app.state.active = 0
            app.state.limit = concurrency
            yield

    app = FastAPI(lifespan=lifespan, docs_url=None, redoc_url=None, openapi_url=None)

    def authenticate(authorization: str = Header(default="")):
        if not hmac.compare_digest(authorization.encode(), f"Bearer {app.state.token}".encode()):
            raise HTTPException(401, "内部审核凭据无效")

    @app.get("/health")
    async def health():
        try:
            reply = await app.state.renderer.get("/health", timeout=2)
            reply.raise_for_status()
        except httpx.HTTPError as error:
            raise HTTPException(503, "网页解析器未就绪") from error
        return {"status": "up"}

    @app.post("/internal/reviews", response_model=ReviewResult, dependencies=[Depends(authenticate)])
    async def review(request: ReviewRequest):
        if app.state.active >= app.state.limit:
            raise HTTPException(429, "审核服务当前已满")
        start = time.monotonic()
        app.state.active += 1
        try:
            async with asyncio.timeout(request.taskTimeoutSeconds):
                result = await app.state.workflow.ainvoke({"request": request})
                return ReviewResult(
                    applicationId=request.applicationId, taskId=request.taskId,
                    model=app.state.model, durationMs=min(180000, int((time.monotonic() - start) * 1000)),
                    decision=result["decision"], summary=result["summary"], findings=result["findings"],
                    visitedPages=[page.url for page in result["pages"]],
                    safetyChecksPassed=result["safe"], samplingComplete=result["adequate"],
                )
        except Exception as error:
            LOG.warning("内部审核失败（%s）", type(error).__name__)
            return ReviewResult(
                applicationId=request.applicationId, taskId=request.taskId,
                model=app.state.model, durationMs=min(180000, int((time.monotonic() - start) * 1000)),
                decision="ERROR", summary="审核超时，或解析器、模型服务暂不可用。",
                visitedPages=[], findings=[], safetyChecksPassed=False, samplingComplete=False,
            )
        finally:
            app.state.active -= 1

    return app


app = create_app()
