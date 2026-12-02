import "server-only";
import { pageCursor, type FFLink } from "@/lib/contracts";

export const ADMIN_COOKIE = "fufulinks_admin";

export function backendFetch(
  path: string,
  init: { method?: string; body?: string; token?: string } = {},
): Promise<Response> {
  const origin = new URL(process.env.FUFULINKS_API_URL ?? "http://127.0.0.1:8080").origin;
  const headers = new Headers({ Accept: "application/json, application/problem+json" });
  if (init.body !== undefined) headers.set("Content-Type", "application/json");
  if (init.token) headers.set("Authorization", `Bearer ${init.token}`);
  return fetch(`${origin}/api/v1${path}`, {
    method: init.method,
    body: init.body,
    headers,
    cache: "no-store",
    redirect: "error",
    signal: AbortSignal.timeout(8000),
  });
}

export async function backendData<T>(path: string): Promise<T> {
  const response = await backendFetch(path);
  if (!response.ok) throw new Error(`FufuLinks API returned ${response.status}`);
  return response.json() as Promise<T>;
}

export async function directoryPage(search: string) {
  const response = await backendFetch(`/links${search}`);
  if (!response.ok) throw new Error(`FufuLinks API returned ${response.status}`);
  // 分页信息保留在响应头，页面数据直接使用协议数组。
  const items = (await response.json()) as FFLink[];
  if (!Array.isArray(items)) throw new Error("FufuLinks API did not return an FFLink array");
  return { items, nextCursor: pageCursor(response.headers.get("X-Next-Cursor")) };
}
