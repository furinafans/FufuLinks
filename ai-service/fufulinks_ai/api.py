import asyncio
import hmac
import logging
import os
import re
import time
from contextlib import asynccontextmanager
from typing import Literal

import httpx
from fastapi import Depends, FastAPI, Header, HTTPException
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from langchain_core.exceptions import OutputParserException
from langchain_openai import ChatOpenAI
from openai import APIConnectionError, APIStatusError, APITimeoutError
from pydantic import BaseModel, ValidationError

from .fetch import PublicNetwork, UnsafeTarget
from .model_transport import ModelTransport, OFFICIAL_PROXY_HOSTS
from .workflow import ModelConfig, ModelResult, ReviewInput, ReviewRequest, ReviewResult, build_workflow

LOG = logging.getLogger(__name__)
DEFAULT_SOCKET = "/run/fufulinks-browser/browser.sock"
MODEL_TEST_TIMEOUT = 12


class ModelTestResult(BaseModel):
    status: Literal["OK", "AUTH_FAILED", "RATE_LIMITED", "QUOTA_EXCEEDED", "NOT_FOUND", "INVALID_REQUEST",
                    "UNREACHABLE", "INVALID_OUTPUT", "TIMEOUT", "UPSTREAM_ERROR"]
    durationMs: int


@asynccontextmanager
async def structured_model(state, config: ModelConfig, *, max_tokens: int, timeout: float):
    host = httpx.URL(config.baseUrl).host
    proxy = (state.proxy or None) if host in OFFICIAL_PROXY_HOSTS else None
    transport = None if proxy else ModelTransport(state.network)
    async with httpx.AsyncClient(proxy=proxy, transport=transport, trust_env=False,
                                 follow_redirects=False, timeout=timeout) as provider_http:
        options = {"extra_body": {"thinking": {"type": "disabled"}}} if config.provider == "deepseek" else {}
        model = ChatOpenAI(model=config.modelName, api_key=config.apiKey.get_secret_value(),
                           base_url=config.baseUrl, max_retries=0, timeout=timeout, max_tokens=max_tokens,
                           http_async_client=provider_http, **options)
        yield model.with_structured_output(ModelResult, method="function_calling")


def provider_error_status(status_code):
    return {
        400: "INVALID_REQUEST", 401: "AUTH_FAILED", 402: "QUOTA_EXCEEDED", 403: "AUTH_FAILED",
        404: "NOT_FOUND", 422: "INVALID_REQUEST", 429: "RATE_LIMITED",
    }.get(status_code, "UPSTREAM_ERROR")


def values(name, default=""):
    return tuple(value.strip() for value in os.environ.get(name, default).split(",") if value.strip())


def create_app():
    @asynccontextmanager
    async def lifespan(app):
        token = os.environ.get("FUFULINKS_AI_INTERNAL_TOKEN", "")
        proxy_value = os.environ.get("FUFULINKS_AI_API_PROXY", "").strip()
        proxy = httpx.URL(proxy_value) if proxy_value else None
        concurrency = int(os.environ.get("FUFULINKS_AI_CONCURRENCY", "2"))
        if not re.fullmatch(r"[A-Za-z0-9._~-]{32,256}", token) or not 1 <= concurrency <= 8:
            raise RuntimeError("AI 审核配置无效。请检查内部令牌和并发设置。")
        if proxy is not None and (proxy.scheme not in {"http", "https"} or not proxy.host
                                  or proxy.path not in {"", "/"} or proxy.query or proxy.fragment):
            raise RuntimeError("AI 模型代理需要有效的 HTTP 或 HTTPS 地址。")

        net = PublicNetwork(values("FUFULINKS_AI_BLOCKED_HOSTS", "furina.blog"),
                            values("FUFULINKS_AI_BLOCKED_CIDRS"))
        socket_path = os.environ.get("FUFULINKS_AI_BROWSER_SOCKET", DEFAULT_SOCKET)
        transport = httpx.AsyncHTTPTransport(uds=socket_path, trust_env=False)
        async with httpx.AsyncClient(transport=transport, base_url="http://browser", timeout=20) as renderer:
            app.state.renderer = renderer
            app.state.network = net
            app.state.proxy = proxy_value
            app.state.token = token
            app.state.active = 0
            app.state.limit = concurrency
            yield

    app = FastAPI(lifespan=lifespan, docs_url=None, redoc_url=None, openapi_url=None)

    @app.exception_handler(RequestValidationError)
    async def invalid_request(_request, _error):
        # FastAPI 默认会回显校验失败的输入，内部请求正文中含模型凭据。
        return JSONResponse(status_code=422, content={"detail": "内部审核请求格式无效"})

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

    @app.post("/internal/model-test", response_model=ModelTestResult, dependencies=[Depends(authenticate)])
    async def test_model(config: ModelConfig):
        if app.state.active >= app.state.limit:
            raise HTTPException(429, "审核服务当前已满")
        start = time.monotonic()
        app.state.active += 1
        try:
            # 测试只发送固定提示，和正式审核共用模型及结构化输出配置。
            async with asyncio.timeout(MODEL_TEST_TIMEOUT):
                async with structured_model(app.state, config, max_tokens=160, timeout=MODEL_TEST_TIMEOUT) as model:
                    output = await model.ainvoke([
                        ("system", "这是模型连通性测试，请使用项目提供的结构化输出。"),
                        ("human", "返回 PASS，summary 写“连接正常”，findings 为空列表。"),
                    ])
            status = "OK" if isinstance(output, ModelResult) and output.summary.strip() else "INVALID_OUTPUT"
        except (TimeoutError, APITimeoutError):
            status = "TIMEOUT"
        except APIStatusError as error:
            status = provider_error_status(error.status_code)
        except (APIConnectionError, httpx.RequestError, UnsafeTarget):
            status = "UNREACHABLE"
        except (OutputParserException, ValidationError):
            status = "INVALID_OUTPUT"
        except Exception as error:
            LOG.warning("模型连通性测试失败（%s）", type(error).__name__)
            status = "UPSTREAM_ERROR"
        finally:
            app.state.active -= 1
        return ModelTestResult(status=status, durationMs=min(15000, int((time.monotonic() - start) * 1000)))

    @app.post("/internal/reviews", response_model=ReviewResult, dependencies=[Depends(authenticate)])
    async def review(request: ReviewRequest):
        if app.state.active >= app.state.limit:
            raise HTTPException(429, "审核服务当前已满")
        start = time.monotonic()
        app.state.active += 1
        config = request.modelConfig
        try:
            async with asyncio.timeout(request.taskTimeoutSeconds):
                async with structured_model(app.state, config, max_tokens=1800, timeout=30) as structured:
                    graph = build_workflow(app.state.network, app.state.renderer, structured)
                    # 采样图只携带审核任务，即使打开工作流调试也不携带模型凭据。
                    sample = ReviewInput(**request.model_dump(exclude={"modelConfig"}))
                    result = await graph.ainvoke({"request": sample})
                return ReviewResult(
                    applicationId=request.applicationId, taskId=request.taskId,
                    model=config.modelName, durationMs=min(180000, int((time.monotonic() - start) * 1000)),
                    decision=result["decision"], summary=result["summary"], findings=result["findings"],
                    visitedPages=[page.url for page in result["pages"]],
                    safetyChecksPassed=result["safe"], samplingComplete=result["adequate"],
                )
        except Exception as error:
            LOG.warning("内部审核失败（%s）", type(error).__name__)
            return ReviewResult(
                applicationId=request.applicationId, taskId=request.taskId,
                model=config.modelName, durationMs=min(180000, int((time.monotonic() - start) * 1000)),
                decision="ERROR", summary="审核超时，或解析器、模型服务暂不可用。",
                visitedPages=[], findings=[], safetyChecksPassed=False, samplingComplete=False,
            )
        finally:
            app.state.active -= 1

    return app


app = create_app()
