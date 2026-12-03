export type Category = {
  code: string;
  name: string;
};

export type FFLink = {
  title: string;
  imgurl: string;
  desc: string;
  siteurl: string;
  tags?: string[];
};

// 申请及手动新增的请求允许附带联系邮箱，分发仍使用 FFLink。
export type LinkSubmission = FFLink & { email?: string };

export type AdminPublishedLink = {
  id: number;
  name: string;
  url: string;
  avatarUrl: string;
  description: string;
  weight: number;
  categories: Category[];
};

export type Page<T> = {
  items: T[];
  nextCursor: number | null;
};

export type ApplicationStatus = "PENDING" | "AI_REVIEWING" | "AI_SUSPECTED" | "APPROVED" | "REJECTED";

export type Receipt = { id: number; status: "PENDING" };

export type Application = {
  id: number;
  name: string;
  url: string;
  avatarUrl: string;
  description: string;
  status: ApplicationStatus;
  linkId: number | null;
  submittedAt: string;
  reviewNote: string | null;
  reviewedAt: string | null;
  reviewSource: "MANUAL" | "AI" | null;
  requestedTags: string[];
};

export type AiReviewHistory = {
  enabled: boolean;
  tasks: {
    taskId: string;
    state: "QUEUED" | "RUNNING" | "COMPLETED" | "CANCELLED";
    attempts: number;
    createdAt: string;
    finishedAt: string | null;
    report: {
      decision: "PASS" | "SUSPECTED" | "ERROR";
      summary: string;
      visitedPages: string[];
      findings: { type: string; page: string; detail: string }[];
      model: string | null;
      rulesVersion: string | null;
      durationMs: number;
    } | null;
  }[];
};

export function pageCursor(value?: string | null): string | undefined {
  if (value && /^[1-9][0-9]{0,18}$/.test(value) && BigInt(value) <= 9_223_372_036_854_775_807n) return value;
  return undefined;
}

export function queryString(params: Record<string, string | number | undefined | null>): string {
  const search = new URLSearchParams();
  for (const [key, value] of Object.entries(params)) {
    if (value != null && value !== "") search.set(key, String(value));
  }
  return search.size ? `?${search}` : "";
}

export function getHttpUrl(value: string): URL | null {
  try {
    const url = new URL(value);
    return (url.protocol === "https:" || url.protocol === "http:") && !url.username && !url.password ? url : null;
  } catch {
    return null;
  }
}

const ffLinkFields = new Set(["title", "imgurl", "desc", "siteurl", "tags"]);

export function readFFLinks(value: unknown): FFLink[] {
  if (!Array.isArray(value) || !value.every(isFFLink)) throw new Error("无效的 FFLink 列表");
  return value;
}

function isFFLink(value: unknown): value is FFLink {
  if (!value || typeof value !== "object") return false;
  const link = value as Record<string, unknown>;
  return Object.keys(link).every((key) => ffLinkFields.has(key))
    && typeof link.title === "string" && !!link.title.trim()
    && typeof link.desc === "string" && !!link.desc.trim()
    && typeof link.siteurl === "string" && /^https?:\/\//.test(link.siteurl) && !!getHttpUrl(link.siteurl)
    && typeof link.imgurl === "string" && /^https?:\/\//.test(link.imgurl) && !!getHttpUrl(link.imgurl)
    && (!Object.hasOwn(link, "tags") || (Array.isArray(link.tags)
      && link.tags.every((tag) => typeof tag === "string" && !!tag.trim())));
}
