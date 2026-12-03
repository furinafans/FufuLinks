import { pageCursor, queryString, readFFLinks, type FFLink } from "@/lib/contracts";

export type Snapshot = { fetchedAt: number; items: FFLink[] };

export const QUERY_COOLDOWN_MS = 30_000;
export const COOLDOWN_KEY = "fufulinks.snapshot.cooldown.v1";
const STORE_NAME = "snapshots";

export function storedDeadline(): number {
  try {
    const value = Number(localStorage.getItem(COOLDOWN_KEY));
    return Number.isFinite(value) ? value : 0;
  } catch {
    return 0;
  }
}

export function rememberDeadline(value: number) {
  try {
    localStorage.setItem(COOLDOWN_KEY, String(value));
  } catch {
    // 浏览器禁止存储时，当前页面仍按内存中的时间执行冷却。
  }
}

export async function queryAllLinks(signal: AbortSignal, onProgress: (size: number) => void): Promise<FFLink[]> {
  const links: FFLink[] = [];
  const seenCursors = new Set<string>();
  let cursor: string | undefined;
  do {
    const response = await fetch(`/api/public/links${queryString({ limit: 100, cursor })}`, {
      cache: "no-store",
      signal: AbortSignal.any([signal, AbortSignal.timeout(12_000)]),
    });
    if (!response.ok) throw new Error("友链服务暂时不可用。");
    const batch = readFFLinks(await response.json());
    const rawCursor = response.headers.get("X-Next-Cursor");
    const next = pageCursor(rawCursor);
    // 权重排序下 ID 可能增大，按游标是否重复判断分页循环。
    if (rawCursor !== null && (!next || !batch.length || seenCursors.has(next))) {
      throw new Error("友链分页游标无效。");
    }
    if (next) seenCursors.add(next);
    links.push(...batch);
    onProgress(links.length);
    cursor = next;
  } while (cursor);
  return links;
}

function openSnapshotStore(): Promise<IDBDatabase> {
  return new Promise((resolve, reject) => {
    const request = indexedDB.open("fufulinks-snapshots", 1);
    request.onupgradeneeded = () => request.result.createObjectStore(STORE_NAME);
    request.onsuccess = () => resolve(request.result);
    request.onerror = () => reject(request.error);
  });
}

export async function loadSnapshot(): Promise<Snapshot | null> {
  const database = await openSnapshotStore();
  try {
    const value = await new Promise<unknown>((resolve, reject) => {
      const request = database.transaction(STORE_NAME).objectStore(STORE_NAME).get("latest");
      request.onsuccess = () => resolve(request.result);
      request.onerror = () => reject(request.error);
    });
    if (!value || typeof value !== "object" || !("fetchedAt" in value) || !("items" in value)
      || typeof value.fetchedAt !== "number" || !Number.isFinite(value.fetchedAt)) return null;
    return { fetchedAt: value.fetchedAt, items: readFFLinks(value.items) };
  } finally {
    database.close();
  }
}

export async function saveSnapshot(snapshot: Snapshot): Promise<void> {
  const database = await openSnapshotStore();
  try {
    await new Promise<void>((resolve, reject) => {
      const transaction = database.transaction(STORE_NAME, "readwrite");
      transaction.objectStore(STORE_NAME).put(snapshot, "latest");
      transaction.oncomplete = () => resolve();
      transaction.onabort = () => reject(transaction.error);
    });
  } finally {
    database.close();
  }
}
