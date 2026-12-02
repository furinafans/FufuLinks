"use client";

import { useEffect, useState } from "react";
import { api, ApiError, errorMessage } from "@/lib/browser-api";

type Resource<T> = { data?: T; error?: string };

export type AdminActions = {
  notify: (message: string) => void;
  onExpired: () => void;
};

export function mutationError(error: unknown, onExpired: () => void) {
  if (error instanceof ApiError && error.status === 401) onExpired();
  return errorMessage(error);
}

export function useResource<T>(path: string, revision: number, onExpired: () => void): Resource<T> {
  const [snapshot, setSnapshot] = useState<{ key: string; value: Resource<T> }>();
  const key = `${revision}:${path}`;

  useEffect(() => {
    const controller = new AbortController();
    // 切换分页或审核状态时终止上一次读取，避免旧请求覆盖当前列表。
    api<T>(path, { signal: controller.signal }).then(
      (data) => {
        if (!controller.signal.aborted) setSnapshot({ key, value: { data } });
      },
      (error) => {
        if (controller.signal.aborted) return;
        if (error instanceof ApiError && error.status === 401) onExpired();
        setSnapshot({ key, value: { error: errorMessage(error) } });
      },
    );
    return () => controller.abort();
  }, [key, path, onExpired]);

  return snapshot?.key === key ? snapshot.value : {};
}
