"use client";

import { Pencil, Plus, Search } from "lucide-react";
import { useState, type FormEvent } from "react";
import { Avatar } from "@/components/avatar";
import { LinkForm, LinkWeightField } from "@/components/link-form";
import { api, ApiError } from "@/lib/browser-api";
import { queryString, type AdminPublishedLink, type Category, type LinkSubmission, type Page } from "@/lib/contracts";
import { PanelFeedback, PanelPagination, SiteUrl } from "./panel-utils";
import { mutationError, useResource, type AdminActions } from "./use-resource";

export function PublishedPanel({ categories, notify, onExpired }: AdminActions & { categories?: Category[] }) {
  const [cursor, setCursor] = useState<number | null>(null);
  const [revision, setRevision] = useState(0);
  const [adding, setAdding] = useState(false);
  const [search, setSearch] = useState("");
  const [query, setQuery] = useState("");
  const path = `admin/links${queryString({ cursor, query })}`;
  const { data, error } = useResource<Page<AdminPublishedLink>>(path, revision, onExpired);
  const reload = () => setRevision((value) => value + 1);

  function refreshList(resetCursor: boolean) {
    // 排序或筛选结果变化后，回到第一页以免游标跳过新的匹配项。
    if (resetCursor) setCursor(null);
    reload();
  }

  function searchLinks(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setCursor(null);
    setQuery(search.trim());
  }

  async function addLink(link: LinkSubmission, weight = 0) {
    await api<{ id: number }>("admin/links", { method: "POST", data: { ...link, weight } });
    setAdding(false);
    refreshList(true);
    notify(`「${link.title}」已发布。`);
  }

  return (
    <section className="surface admin-panel" aria-labelledby="published-title">
      <div className="panel-header">
        <h2 id="published-title">已发布友链</h2>
        <button type="button" className="button button-primary button-small" disabled={adding}
          aria-expanded={adding} aria-controls="add-link-form" onClick={() => setAdding(true)}>
          <Plus size={16} aria-hidden />添加友链
        </button>
      </div>
      <div id="add-link-form" className="admin-link-form" hidden={!adding}>
        {adding && <LinkForm categories={categories ?? null} heading="添加友链"
          description="提交后将立即发布到公开目录。" submitLabel="发布友链" allowWeight
          emailHint="选填，供管理员联系站长，仅保存在录入记录中。"
          onSubmit={addLink} onCancel={() => setAdding(false)} formatError={(error) => mutationError(error, onExpired)} />}
      </div>
      <form className="published-search" role="search" aria-label="搜索已发布友链" onSubmit={searchLinks}>
        <div className="field">
          <label htmlFor="published-query">查找友链</label>
          <input id="published-query" type="search" placeholder="站点名称、网址或 ID" maxLength={2048}
            value={search} onChange={(event) => setSearch(event.target.value)} />
        </div>
        <button type="submit" className="button button-secondary button-small"><Search size={15} aria-hidden />搜索</button>
        {query && <button type="button" className="button button-secondary button-small" onClick={() => {
          setSearch("");
          setQuery("");
          setCursor(null);
        }}>清除</button>}
      </form>
      {!data || data.items.length === 0
        ? <PanelFeedback error={error} onRetry={reload}
          empty={data ? (query ? "未找到匹配的友链" : "暂无已发布友链") : undefined} />
        : (
          <ul className="published-list" role="list">
            {data.items.map((item) => <PublishedRow key={item.id} item={item} categories={categories}
              onChange={(resetCursor) => refreshList(resetCursor || !!query || data.items.length === 1)}
              notify={notify} onExpired={onExpired} />)}
          </ul>
        )}
      <PanelPagination cursor={cursor} nextCursor={data?.nextCursor ?? null} onChange={setCursor} />
    </section>
  );
}

function PublishedRow({ item, categories, notify, onExpired, onChange }: AdminActions & {
  item: AdminPublishedLink;
  categories?: Category[];
  onChange: (resetCursor: boolean) => void;
}) {
  const [action, setAction] = useState<"edit" | "weight" | "withdraw" | null>(null);
  const [pending, setPending] = useState(false);
  const [error, setError] = useState("");
  const editingWeight = action === "weight";
  const editing = action === "edit";
  const actionId = `published-action-${item.id}`;
  const linkPath = `admin/links/${item.id}`;

  function selectAction(next: typeof action) {
    setAction((current) => current === next ? null : next);
    setError("");
  }

  async function updateLink(link: LinkSubmission, weight = item.weight) {
    setPending(true);
    try {
      await api(linkPath, { method: "PUT", data: { ...link, weight } });
      setAction(null);
      notify(`「${link.title}」的友链资料已更新。`);
      onChange(weight !== item.weight);
    } finally {
      setPending(false);
    }
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!action || pending) return;
    const data = editingWeight ? { weight: Number(new FormData(event.currentTarget).get("weight")) } : undefined;
    setPending(true);
    setError("");
    try {
      if (editingWeight) {
        await api(`${linkPath}/weight`, { method: "PATCH", data });
      } else {
        await api(linkPath, { method: "DELETE" });
      }
      notify(editingWeight ? `「${item.name}」的排序权重已更新。` : `「${item.name}」已下架。`);
      onChange(editingWeight);
    } catch (error) {
      if (!editingWeight && error instanceof ApiError && error.status === 404) {
        notify("该友链已不在公开目录中。");
        onChange(false);
      } else {
        setError(mutationError(error, onExpired));
      }
    } finally {
      setPending(false);
    }
  }

  return (
    <li className="published-row">
      <div className="published-site">
        <Avatar key={item.avatarUrl} src={item.avatarUrl} />
        <div className="published-site-info">
          <div className="published-site-name">
            <h3>{item.name}</h3>
            <span className="published-id" title="友链 ID">#{item.id}</span>
          </div>
          <div className="published-site-url" title={item.url}><SiteUrl value={item.url} /></div>
        </div>
      </div>
      <div className="published-description">
        <p>{item.description}</p>
        {item.categories.length > 0 && <ul className="link-tags">
          {item.categories.map(({ code, name }) => <li key={code}>{name}</li>)}
        </ul>}
      </div>
      <div className="published-actions">
        <button type="button" className="button button-secondary button-small" disabled={pending}
          aria-expanded={editing} aria-controls={actionId} onClick={() => selectAction("edit")}>
          <Pencil size={13} aria-hidden />编辑
        </button>
        <button type="button" className="button button-secondary button-small published-weight" disabled={pending}
          aria-label={`编辑权重（${item.weight}）`} aria-expanded={editingWeight} aria-controls={actionId}
          onClick={() => selectAction("weight")}>
          <Pencil size={13} aria-hidden />权重 <strong>{item.weight}</strong>
        </button>
        <button type="button" className="button button-secondary button-small" disabled={pending}
          aria-label="下架友链" aria-expanded={action === "withdraw"} aria-controls={actionId}
          onClick={() => selectAction("withdraw")}>下架</button>
      </div>
      <div id={actionId} className={editing ? "published-action-panel published-editor" : "published-action-panel"} hidden={!action}>
        {editing && <LinkForm categories={categories ?? item.categories} heading="编辑友链"
          description="保存后，修改将显示在公开目录。" submitLabel="保存修改" allowWeight
          initialValues={{ title: item.name, siteurl: item.url, imgurl: item.avatarUrl, desc: item.description,
            tags: item.categories.map(({ code }) => code), weight: item.weight }}
          onSubmit={updateLink} onCancel={() => selectAction(null)} formatError={(error) => mutationError(error, onExpired)} />}
        {(editingWeight || action === "withdraw") && <form key={action}
          className={editingWeight ? "review-form" : "withdraw-confirm"} onSubmit={submit}>
          {editingWeight
            ? <LinkWeightField defaultValue={item.weight} disabled={pending} required />
            : <p>下架后，「{item.name}」将从公开目录移除。</p>}
          {error && <p className="message error-message" role="alert">{error}</p>}
          <div className="form-actions">
            <button className={`button button-small ${editingWeight ? "button-primary" : "button-danger"}`}
              type="submit" disabled={pending}>
              {editingWeight ? (pending ? "正在保存…" : "保存权重") : (pending ? "正在下架…" : "确认下架")}
            </button>
            <button className="button button-secondary button-small" type="button" disabled={pending}
              onClick={() => selectAction(null)}>取消</button>
          </div>
        </form>}
      </div>
    </li>
  );
}
