"use client";

import { Plus } from "lucide-react";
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
  const { data, error } = useResource<Page<AdminPublishedLink>>(`admin/links${queryString({ cursor })}`, revision, onExpired);
  const reload = () => setRevision((value) => value + 1);

  async function addLink(link: LinkSubmission, weight = 0) {
    await api<{ id: number }>("admin/links", { method: "POST", data: { ...link, weight } });
    setAdding(false);
    // 新友链按 ID 倒序出现在第一页。
    setCursor(null);
    reload();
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
      {!data || data.items.length === 0
        ? <PanelFeedback error={error} onRetry={reload} empty={data ? "暂无已发布友链" : undefined} />
        : (
          <div className="admin-list">
            {data.items.map((item) => (
              <article className="admin-item" key={item.id}>
                <Avatar key={item.avatarUrl} src={item.avatarUrl} />
                <div className="admin-item-main">
                  <h3>{item.name}</h3>
                  <SiteUrl value={item.url} />
                  <p>{item.description}</p>
                  {item.categories.length > 0 && <ul className="link-tags">
                    {item.categories.map((category) => <li key={category.code}>{category.name}</li>)}
                  </ul>}
                  <div className="form-actions withdraw-start">
                    <WeightEditor item={item} notify={(message) => { notify(message); reload(); }} onExpired={onExpired} />
                    <Withdraw item={item} notify={(message) => { notify(message); reload(); }} onExpired={onExpired} />
                  </div>
                </div>
              </article>
            ))}
          </div>
        )}
      <PanelPagination cursor={cursor} nextCursor={data?.nextCursor ?? null} onChange={setCursor} />
    </section>
  );
}

function WeightEditor({ item, notify, onExpired }: AdminActions & { item: AdminPublishedLink }) {
  const [editing, setEditing] = useState(false);
  const [pending, setPending] = useState(false);
  const [error, setError] = useState("");

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const weight = Number(new FormData(event.currentTarget).get("weight"));
    setPending(true);
    setError("");
    try {
      await api(`admin/links/${item.id}/weight`, { method: "PATCH", data: { weight } });
      setEditing(false);
      notify(`「${item.name}」的排序权重已更新。`);
    } catch (error) {
      setError(mutationError(error, onExpired));
    } finally {
      setPending(false);
    }
  }

  if (!editing) return <button type="button" className="button button-secondary button-small"
    onClick={() => setEditing(true)}>编辑权重（{item.weight}）</button>;

  return (
    <form className="review-form" onSubmit={save}>
      <LinkWeightField defaultValue={item.weight} disabled={pending} required />
      {error && <p className="message error-message" role="alert">{error}</p>}
      <div className="form-actions">
        <button className="button button-primary button-small" type="submit" disabled={pending}>
          {pending ? "正在保存…" : "保存权重"}
        </button>
        <button className="button button-secondary button-small" type="button" disabled={pending}
          onClick={() => { setEditing(false); setError(""); }}>取消</button>
      </div>
    </form>
  );
}

function Withdraw({ item, notify, onExpired }: AdminActions & { item: AdminPublishedLink }) {
  const [confirm, setConfirm] = useState(false);
  const [pending, setPending] = useState(false);
  const [error, setError] = useState("");

  async function withdraw() {
    setPending(true);
    setError("");
    try {
      await api(`admin/links/${item.id}/withdraw`, { method: "POST" });
      notify(`「${item.name}」已下架。`);
    } catch (error) {
      if (error instanceof ApiError && error.status === 404) {
        notify("该友链已不在公开目录中。");
      } else {
        setError(mutationError(error, onExpired));
      }
    } finally {
      setPending(false);
    }
  }

  if (!confirm) return <button type="button" className="button button-secondary button-small"
    onClick={() => setConfirm(true)}>下架友链</button>;

  return (
    <div className="withdraw-confirm">
      <p>下架后，「{item.name}」将从公开目录移除。</p>
      {error && <p className="message error-message" role="alert">{error}</p>}
      <div className="form-actions">
        <button type="button" className="button button-danger button-small" onClick={withdraw} disabled={pending}>
          {pending ? "正在下架…" : "确认下架"}
        </button>
        <button type="button" className="button button-secondary button-small" disabled={pending}
          onClick={() => { setConfirm(false); setError(""); }}>取消</button>
      </div>
    </div>
  );
}
