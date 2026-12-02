from contextlib import asynccontextmanager
from os import environ
from pathlib import Path

from fastapi import FastAPI, HTTPException
from playwright.async_api import Browser, async_playwright
from pydantic import BaseModel, ConfigDict, Field

from .fetch import MAX_HTML_BYTES

BLOCK_ALL = """<meta http-equiv="Content-Security-Policy"
 content="default-src 'none'; base-uri 'none'; form-action 'none'; frame-src 'none'">"""

EXTRACT = """
() => {
    const body = document.body;
    if (!body || document.querySelector("meta[http-equiv='refresh' i]")) {
        return {title: "", text: "", links: [], signals: []};
    }
    const main = body.querySelector("main, article, [role='main']");
    const signals = [];
    if (body.querySelector("input[type='password']")) signals.push("含密码输入框");
    if (body.querySelector("a[download]")) signals.push("含直接下载链接");
    if (body.querySelector("iframe, object, embed")) signals.push("含嵌入内容，本次仅检查可读取的页面文本");
    const clean = (value, length) => value.replace(/\\s+/g, " ").trim().slice(0, length);
    const primary = clean(main?.innerText || "", 8500);
    const secondary = clean(body.innerText || "", primary ? 2200 : 11000);
    const links = [...(main?.querySelectorAll("a[href]") || []), ...body.querySelectorAll("a[href]")];
    const unique = new Map();
    for (const link of links) {
        const href = link.getAttribute("href");
        if (href && href.length <= 2048 && !unique.has(href)) unique.set(href, clean(link.innerText || "", 120));
        if (unique.size >= 160) break;
    }
    return {title: clean(document.title, 200), text: clean(primary && !secondary.includes(primary)
            ? primary + " " + secondary : secondary, 12000),
        links: [...unique].map(([href, label]) => ({href, label})), signals};
}
"""


class RenderRequest(BaseModel):
    model_config = ConfigDict(extra="forbid")
    html: str = Field(max_length=MAX_HTML_BYTES)


class Candidate(BaseModel):
    href: str = Field(max_length=2048)
    label: str = Field(max_length=120)


class PageContent(BaseModel):
    title: str = Field(max_length=200)
    text: str = Field(max_length=12000)
    links: list[Candidate] = Field(max_length=160)
    signals: list[str] = Field(max_length=3)


async def extract(browser: Browser, html: str) -> PageContent:
    # 浏览器容器没有网络。禁用脚本、资源、下载和 Service Worker 再限制一层。
    context = await browser.new_context(java_script_enabled=False, service_workers="block",
                                        accept_downloads=False, offline=True)
    try:
        async def abort(route):
            await route.abort()

        await context.route("**/*", abort)
        page = await context.new_page()
        await page.set_content(BLOCK_ALL + html, wait_until="domcontentloaded", timeout=5000)
        content = await page.evaluate(EXTRACT)
        if page.url != "about:blank":
            return PageContent(title="", text="", links=[], signals=[])
        return PageContent.model_validate(content)
    finally:
        await context.close()


@asynccontextmanager
async def lifespan(app):
    async with async_playwright() as playwright:
        app.state.browser = await playwright.chromium.launch(
            headless=True, args=["--disable-background-networking"])
        app.state.active = 0
        app.state.limit = int(environ.get("FUFULINKS_AI_CONCURRENCY", "2"))
        try:
            yield
        finally:
            await app.state.browser.close()


app = FastAPI(lifespan=lifespan, docs_url=None, redoc_url=None, openapi_url=None)


@app.get("/health")
async def health():
    return {"status": "up"}


@app.post("/render", response_model=PageContent)
async def render(request: RenderRequest):
    if app.state.active >= app.state.limit:
        raise HTTPException(429, "解析器已满")
    app.state.active += 1
    try:
        return await extract(app.state.browser, request.html)
    finally:
        app.state.active -= 1


if __name__ == "__main__":
    import uvicorn

    socket_path = Path("/run/fufulinks-browser/browser.sock")
    # 容器重建后清理同一路径的旧套接字，目录内不存放业务文件。
    if socket_path.is_socket():
        socket_path.unlink()
    uvicorn.run(app, uds=str(socket_path), access_log=False, limit_concurrency=16)
