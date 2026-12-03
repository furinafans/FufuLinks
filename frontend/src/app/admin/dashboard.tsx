"use client";

import { ClipboardList, Globe, LogOut, Settings2, Tag } from "lucide-react";
import { useRouter } from "next/navigation";
import { useCallback, useState } from "react";
import { api } from "@/lib/browser-api";
import type { Category } from "@/lib/contracts";
import { ApplicationsPanel } from "./applications";
import { AiSettingsPanel } from "./ai-settings";
import { CategoriesPanel } from "./categories";
import { PublishedPanel } from "./published";
import { mutationError, useResource } from "./use-resource";

const panels = [
  { id: "applications", label: "友链申请", icon: ClipboardList },
  { id: "published", label: "已发布友链", icon: Globe },
  { id: "categories", label: "标签管理", icon: Tag },
  { id: "ai-settings", label: "AI 设置", icon: Settings2 },
] as const;

export function Dashboard() {
  const router = useRouter();
  const [panel, setPanel] = useState<(typeof panels)[number]["id"]>("applications");
  const [message, setMessage] = useState("");
  const [logoutError, setLogoutError] = useState("");
  const [loggingOut, setLoggingOut] = useState(false);
  const [categoryRevision, setCategoryRevision] = useState(0);
  const onExpired = useCallback(() => router.refresh(), [router]);
  const categories = useResource<Category[]>("public/categories", categoryRevision, onExpired);

  async function logout() {
    setLoggingOut(true);
    setLogoutError("");
    try {
      await api("admin/logout", { method: "POST" });
      router.refresh();
    } catch (error) {
      setLogoutError(mutationError(error, onExpired));
      setLoggingOut(false);
    }
  }

  return (
    <div className="wrap admin-page">
      <div className="section-head admin-head">
        <div><h1>管理台</h1><p>审核申请、维护标签和管理已发布的友链。</p></div>
        <button className="button button-secondary button-small" onClick={logout} disabled={loggingOut} type="button">
          <LogOut size={16} aria-hidden />{loggingOut ? "正在退出…" : "退出登录"}
        </button>
      </div>
      {logoutError && <p className="message error-message" role="alert">{logoutError}</p>}
      <nav className="admin-nav" aria-label="管理台功能">
        {panels.map(({ id, label, icon: Icon }) => (
          <button key={id} type="button" aria-pressed={panel === id} onClick={() => {
            setPanel(id);
            setMessage("");
          }}><Icon size={17} aria-hidden />{label}</button>
        ))}
      </nav>
      {message && <p className="message success-message" role="status">{message}</p>}
      {panel === "applications" && <ApplicationsPanel categories={categories.data} categoriesError={categories.error}
        notify={setMessage} onExpired={onExpired} />}
      {panel === "published" && <PublishedPanel categories={categories.data} notify={setMessage} onExpired={onExpired} />}
      {panel === "categories" && <CategoriesPanel categories={categories.data} resourceError={categories.error}
        onUpdate={() => setCategoryRevision((value) => value + 1)} notify={setMessage} onExpired={onExpired} />}
      {panel === "ai-settings" && <AiSettingsPanel notify={setMessage} onExpired={onExpired} />}
    </div>
  );
}
