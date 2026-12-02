export type Category = {
  code: string;
  name: string;
};

export type FFLink = {
  name: string;
  url: string;
  avatar: string;
  description: string;
  category?: string;
};

export type AdminPublishedLink = {
  id: number;
  name: string;
  url: string;
  avatarUrl: string;
  description: string;
  categories: Category[];
};

export type Page<T> = {
  items: T[];
  nextCursor: number | null;
};

export type ApplicationStatus = "PENDING" | "APPROVED" | "REJECTED";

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
  requestedCategory: string | null;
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
