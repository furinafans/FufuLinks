import httpcore
import httpx

from .fetch import PublicNetwork

# 对自定义网关使用本地 DNS 校验和固定 IP；已知官方端点可使用部署提供的代理。
OFFICIAL_PROXY_HOSTS = {"api.deepseek.com", "api.openai.com"}


class ModelTransport(httpx.AsyncBaseTransport):
    def __init__(self, network: PublicNetwork):
        self.pool = httpcore.AsyncConnectionPool(
            ssl_context=httpcore.default_ssl_context(), network_backend=network, max_connections=2,
        )

    async def handle_async_request(self, request: httpx.Request) -> httpx.Response:
        response = await self.pool.handle_async_request(httpcore.Request(
            method=request.method,
            url=httpcore.URL(scheme=request.url.raw_scheme, host=request.url.raw_host,
                             port=request.url.port, target=request.url.raw_path),
            headers=request.headers.raw,
            content=request.stream,
            extensions=request.extensions,
        ))
        return httpx.Response(response.status, headers=response.headers, extensions=response.extensions,
                              stream=ModelResponseStream(response))

    async def aclose(self):
        await self.pool.aclose()


class ModelResponseStream(httpx.AsyncByteStream):
    def __init__(self, response):
        self.response = response

    async def __aiter__(self):
        async for chunk in self.response.aiter_stream():
            yield chunk

    async def aclose(self):
        await self.response.aclose()
