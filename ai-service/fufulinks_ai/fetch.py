import asyncio
import ipaddress
import re
import socket
from dataclasses import dataclass
from urllib.parse import urljoin, urlsplit

import httpcore
import httpx

MAX_HTML_BYTES = 512 * 1024
MAX_REDIRECTS = 4
REDIRECTS = {301, 302, 303, 307, 308}
TRANSITION_NETWORKS = tuple(ipaddress.ip_network(value) for value in (
    "64:ff9b::/96", "64:ff9b:1::/48", "2001::/32", "2002::/16",
))
LABEL = re.compile(r"[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?", re.ASCII)
CHARSET = re.compile(r"""charset\s*=\s*["']?([a-z0-9_.-]+)""", re.IGNORECASE)
CHARSETS = {
    "utf-8", "utf8", "gbk", "gb2312", "gb18030", "big5", "shift_jis",
    "iso-8859-1", "windows-1252", "us-ascii",
}


class UnsafeTarget(Exception):
    """站点地址、解析结果或重定向超出允许范围。"""


class UnreadablePage(Exception):
    """公网页面不可达，或无法在预算内读取 HTML。"""


def normalize_url(value: str) -> str:
    if not value or len(value) > 2048 or "\\" in value or any(ord(c) < 33 or ord(c) == 127 for c in value):
        raise UnsafeTarget("地址格式不受支持")
    try:
        raw = urlsplit(value)
        url = httpx.URL(value)
        if (not raw.netloc or raw.username is not None or raw.password is not None
                or url.scheme not in {"http", "https"} or not url.host):
            raise UnsafeTarget("只接受无凭据的 HTTP 或 HTTPS 地址")
        default_port = 443 if url.scheme == "https" else 80
        if raw.port is not None and raw.port != default_port:
            raise UnsafeTarget("只允许 HTTP 和 HTTPS 的标准端口")
        hostname = url.raw_host.decode("ascii").lower().rstrip(".")
        try:
            ipaddress.ip_address(hostname)
        except ValueError:
            if (len(hostname) > 253 or "." not in hostname
                    or not all(LABEL.fullmatch(part) for part in hostname.split("."))):
                raise UnsafeTarget("只接受完整的站点域名")
        normalized = str(url.copy_with(host=hostname, fragment=None))
        if len(normalized) > 2048:
            raise UnsafeTarget("规范化后的地址过长")
        return normalized
    except (ValueError, httpx.InvalidURL) as error:
        raise UnsafeTarget("地址无法解析") from error


def site_host(url: str) -> str:
    return (urlsplit(url).hostname or "").removeprefix("www.")


def page_path(url: str) -> str:
    return urlsplit(url).path or "/"


class PublicNetwork(httpcore.AsyncNetworkBackend):
    def __init__(self, blocked_hosts=(), blocked_networks=()):
        self.blocked_hosts = tuple(host.lower().rstrip(".") for host in blocked_hosts)
        self.blocked_networks = tuple(ipaddress.ip_network(value, strict=False) for value in blocked_networks)
        self.backend = httpcore.AnyIOBackend()

    def check_host(self, host):
        blocked = ("local", "localhost", "internal", "onion", "home.arpa", *self.blocked_hosts)
        if any(host == suffix or host.endswith("." + suffix) for suffix in blocked):
            raise UnsafeTarget("禁止访问内部域名或平台基础设施")

    def check_address(self, value):
        address = ipaddress.ip_address(value)
        if (not address.is_global or address.is_multicast or address.is_reserved
                or getattr(address, "is_site_local", False) or getattr(address, "ipv4_mapped", None)
                or any(address in network for network in (*TRANSITION_NETWORKS, *self.blocked_networks))):
            raise UnsafeTarget("DNS 或连接地址包含受限地址")
        return str(address)

    async def connect_tcp(self, host, port, timeout=None, local_address=None, socket_options=None):
        self.check_host(host)
        if port not in (80, 443) or local_address is not None:
            raise UnsafeTarget("连接端口或来源地址不受支持")
        try:
            async with asyncio.timeout(timeout):
                records = await asyncio.get_running_loop().getaddrinfo(host, port, type=socket.SOCK_STREAM)
                # 先校验完整 DNS 结果，再仅拨号数字地址，TLS 仍由 HTTP Core 用原域名校验。
                addresses = list(dict.fromkeys(self.check_address(record[4][0]) for record in records))
                for address in addresses[:4]:
                    try:
                        stream = await self.backend.connect_tcp(address, port, timeout, None, socket_options)
                    except (httpcore.ConnectError, httpcore.ConnectTimeout):
                        continue
                    peer = stream.get_extra_info("server_addr")
                    if not peer or str(ipaddress.ip_address(peer[0])) != address:
                        await stream.aclose()
                        raise UnsafeTarget("实际连接目标与已校验地址不符")
                    return stream
        except (TimeoutError, OSError) as error:
            raise httpcore.ConnectError("Public host unavailable") from error
        raise httpcore.ConnectError("Public host unavailable")

    async def connect_unix_socket(self, *args, **kwargs):
        raise UnsafeTarget("站点抓取禁止使用 Unix Socket")

    async def sleep(self, seconds):
        await asyncio.sleep(seconds)


@dataclass(frozen=True)
class HtmlPage:
    url: str
    html: str


def header(response, name):
    return next((value.decode("latin-1") for key, value in response.headers if key.lower() == name), "")


async def fetch_html(pool: httpcore.AsyncConnectionPool, start_url: str) -> HtmlPage:
    current = original = normalize_url(start_url)
    for redirect_count in range(MAX_REDIRECTS + 1):
        try:
            async with pool.stream("GET", current, headers=[
                ("Accept", "text/html, application/xhtml+xml"),
                ("Accept-Encoding", "identity"),
                ("User-Agent", "FufuLinks-Review/1.0"),
            ]) as response:
                if response.status in REDIRECTS:
                    location = header(response, b"location")
                    if not location or redirect_count == MAX_REDIRECTS:
                        raise UnreadablePage("重定向缺失或超过上限")
                    destination = normalize_url(urljoin(current, location))
                    if (site_host(destination) != site_host(original)
                            or current.startswith("https:") and not destination.startswith("https:")):
                        raise UnsafeTarget("重定向离开原站点或降低了连接安全性")
                    current = destination
                    continue
                if response.status != 200:
                    raise UnreadablePage(f"站点返回 HTTP {response.status}")
                content_type = header(response, b"content-type")
                if content_type.split(";", 1)[0].strip().lower() not in {"text/html", "application/xhtml+xml"}:
                    raise UnreadablePage("响应不是可检查的 HTML 页面")
                if header(response, b"content-encoding").strip().lower() not in {"", "identity"}:
                    raise UnreadablePage("站点返回了不受支持的压缩格式")
                data = bytearray()
                async for chunk in response.aiter_stream():
                    if len(data) + len(chunk) > MAX_HTML_BYTES:
                        raise UnreadablePage("HTML 超出读取上限")
                    data.extend(chunk)
                charset = CHARSET.search(content_type) or CHARSET.search(data[:4096].decode("ascii", "ignore"))
                encoding = charset[1].lower() if charset else "utf-8"
                return HtmlPage(current, data.decode(encoding if encoding in CHARSETS else "utf-8", errors="replace"))
        except (httpcore.NetworkError, httpcore.TimeoutException, httpcore.ProtocolError) as error:
            raise UnreadablePage("连接失败或站点响应无效") from error
    raise UnreadablePage("重定向超出上限")
