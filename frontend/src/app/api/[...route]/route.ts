import { NextRequest, NextResponse } from "next/server";
import { ADMIN_COOKIE, backendFetch } from "@/lib/backend";

type Context = { params: Promise<{ route: string[] }> };

const noStore = { "Cache-Control": "no-store" };
const slug = "[A-Za-z0-9]+(?:-[A-Za-z0-9]+)*";
const adminRoutes: { method: string; path: RegExp }[] = [
  { method: "GET", path: /^applications$/ },
  { method: "GET", path: /^ai-settings$/ },
  { method: "PATCH", path: /^ai-settings$/ },
  { method: "POST", path: /^ai-settings\/models$/ },
  { method: "PATCH", path: /^ai-settings\/models\/[1-9]\d*$/ },
  { method: "DELETE", path: /^ai-settings\/models\/[1-9]\d*$/ },
  { method: "POST", path: /^ai-settings\/test$/ },
  { method: "GET", path: /^links$/ },
  { method: "POST", path: /^links$/ },
  { method: "GET", path: /^links\/[1-9]\d*$/ },
  { method: "PUT", path: /^links\/[1-9]\d*$/ },
  { method: "DELETE", path: /^links\/[1-9]\d*$/ },
  { method: "PATCH", path: /^links\/[1-9]\d*\/weight$/ },
  { method: "POST", path: /^applications\/[1-9]\d*\/decision$/ },
  { method: "GET", path: /^applications\/[1-9]\d*\/ai-review$/ },
  { method: "POST", path: /^applications\/[1-9]\d*\/ai-review$/ },
  { method: "POST", path: /^categories$/ },
  { method: "PATCH", path: new RegExp(`^categories/${slug}$`) },
  { method: "POST", path: /^links\/[1-9]\d*\/withdraw$/ },
];

function problem(status: number, detail: string) {
  return NextResponse.json({ status, detail }, { status, headers: noStore });
}

function forward(response: Response, publicRead = false) {
  const headers = new Headers({ ...noStore, "Content-Type": response.headers.get("content-type") ?? "application/json" });
  const cursor = response.headers.get("X-Next-Cursor");
  if (cursor) headers.set("X-Next-Cursor", cursor);
  if (publicRead) {
    headers.set("Access-Control-Allow-Origin", "*");
    headers.set("Access-Control-Expose-Headers", "X-Next-Cursor");
  }
  return new NextResponse(response.body, {
    status: response.status,
    headers,
  });
}

async function handler(request: NextRequest, context: Context) {
  const [scope, ...segments] = (await context.params).route;
  const path = segments.join("/");
  const method = request.method;
  const origin = request.headers.get("origin");
  // Next.js 可能按内部地址构建 nextUrl，浏览器使用请求头里的实际 Host。
  const protocol = request.headers.get("x-forwarded-proto") === "https" ? "https:" : request.nextUrl.protocol;
  const expectedOrigin = `${protocol}//${request.headers.get("host") ?? request.nextUrl.host}`;
  if (method !== "GET" && (origin && origin !== expectedOrigin
      || request.headers.get("sec-fetch-site") === "cross-site")) {
    return problem(403, "请从 FufuLinks 页面发起此操作。");
  }

  try {
    const search = request.nextUrl.search;
    if (scope === "public" && method === "GET" && ["links", "categories"].includes(path)) {
      return forward(await backendFetch(`/${path}${search}`), true);
    }
    if (scope === "public" && method === "POST" && path === "applications") {
      return forward(await backendFetch("/applications", { method, body: await request.text() }));
    }
    if (scope !== "admin") return problem(404, "接口不存在。");

    if (method === "POST" && path === "login") {
      const upstream = await backendFetch("/admin/login", { method, body: await request.text() });
      if (!upstream.ok) return forward(upstream);
      const data = (await upstream.json()) as { token?: unknown; expiresIn?: unknown };
      if (typeof data.token !== "string" || typeof data.expiresIn !== "number" || data.expiresIn <= 0) {
        return problem(502, "登录服务返回了无效会话。");
      }
      const response = new NextResponse(null, { status: 204, headers: noStore });
      // 浏览器只保存 HttpOnly Cookie，后端 token 由服务端转发。
      response.cookies.set(ADMIN_COOKIE, data.token, {
        httpOnly: true, sameSite: "strict", secure: protocol === "https:",
        path: "/", maxAge: data.expiresIn,
      });
      return response;
    }

    const token = request.cookies.get(ADMIN_COOKIE)?.value;
    if (method === "POST" && path === "logout") {
      if (token) {
        const upstream = await backendFetch("/admin/logout", { method, token });
        if (!upstream.ok && upstream.status !== 401) return forward(upstream);
      }
      const response = new NextResponse(null, { status: 204, headers: noStore });
      response.cookies.delete(ADMIN_COOKIE);
      return response;
    }

    if (!adminRoutes.some((entry) => entry.method === method && entry.path.test(path))) {
      return problem(404, "接口不存在。");
    }
    if (!token) return problem(401, "请先登录管理员账号。");
    const body = method === "GET" || method === "DELETE" || path.endsWith("/withdraw") || path.endsWith("/ai-review")
      ? undefined : await request.text();
    // 模型探测需要等待供应商响应，为审核服务的测试超时留出转发余量。
    const timeoutMs = path === "ai-settings/test" ? 17000 : undefined;
    const upstream = await backendFetch(`/admin/${path}${search}`, { method, body, token, timeoutMs });
    const response = forward(upstream);
    if (upstream.status === 401) response.cookies.delete(ADMIN_COOKIE);
    return response;
  } catch {
    return problem(502, "暂时无法连接友链服务，请稍后重试。");
  }
}

export { handler as GET, handler as POST, handler as PUT, handler as PATCH, handler as DELETE };
