export class ApiError extends Error {
  constructor(readonly status: number, message: string) {
    super(message);
  }
}

type Problem = { detail?: unknown; errors?: { field: string; message: string }[] };

const fieldNames: Record<string, string> = {
  title: "名称", siteurl: "站点地址", imgurl: "头像地址", desc: "简介", tags: "标签",
  name: "名称", slug: "标签标识", email: "联系邮箱",
  provider: "模型供应商", baseUrl: "API 基址", modelName: "模型名称", apiKey: "API Key",
};

export async function api<T>(
  path: string,
  options: { method?: string; data?: unknown; signal?: AbortSignal } = {},
): Promise<T> {
  let response: Response;
  try {
    response = await fetch(`/api/${path}`, {
      method: options.method,
      headers: options.data === undefined ? undefined : { "Content-Type": "application/json" },
      body: options.data === undefined ? undefined : JSON.stringify(options.data),
      cache: "no-store",
      signal: options.signal,
    });
  } catch (error) {
    if (options.signal?.aborted) throw error;
    throw new ApiError(0, "连接失败，请稍后重试。");
  }
  if (!response.ok) {
    const problem: Problem | null = await response.json().catch(() => null);
    const details = problem?.errors?.map(({ field, message }) => `${fieldNames[field] ?? field}：${message}`);
    const fallback = response.status >= 500 ? "友链服务暂时不可用，请稍后重试。" : "请求未完成，请检查后重试。";
    const detail = typeof problem?.detail === "string" ? problem.detail : fallback;
    throw new ApiError(response.status, details?.length ? details.join("；") : detail);
  }
  return response.status === 204 ? (undefined as T) : (response.json() as Promise<T>);
}

export function errorMessage(error: unknown): string {
  return error instanceof ApiError ? error.message : "操作未完成，请稍后重试。";
}
