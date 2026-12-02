"use client";

import { Check, ChevronDown, X } from "lucide-react";
import { useState, type FormEvent } from "react";
import { Avatar } from "@/components/avatar";
import { api, ApiError } from "@/lib/browser-api";
import { queryString, type Application, type ApplicationStatus, type Category, type Page } from "@/lib/contracts";
import { PanelFeedback, PanelPagination, SiteUrl } from "./panel-utils";
import { mutationError, useResource, type AdminActions } from "./use-resource";

const statuses: Record<ApplicationStatus, string> = {
  PENDING: "待审核",
  APPROVED: "已通过",
  REJECTED: "已驳回",
};

const dateFormat = new Intl.DateTimeFormat("zh-CN", { dateStyle: "medium", timeStyle: "short" });

function formatDate(value: string) {
  // 后端连接会话使用 UTC，响应中的申请与审核时间没有时区后缀。
  const instant = new Date(value.endsWith("Z") ? value : `${value}Z`);
  return Number.isNaN(instant.getTime()) ? value : dateFormat.format(instant);
}

export function ApplicationsPanel({ categories, categoriesError, notify, onExpired }: AdminActions & {
  categories?: Category[];
  categoriesError?: string;
}) {
  const [status, setStatus] = useState<ApplicationStatus>("PENDING");
  const [cursor, setCursor] = useState<number | null>(null);
  const [revision, setRevision] = useState(0);
  const { data, error } = useResource<Page<Application>>(
    `admin/applications${queryString({ status, cursor })}`, revision, onExpired,
  );
  const reload = () => setRevision((value) => value + 1);

  return (
    <section className="surface admin-panel" aria-labelledby="queue-title">
      <div className="panel-header"><h2 id="queue-title">申请列表</h2></div>
      <div className="filters admin-filters" role="group" aria-label="申请状态">
        {(Object.keys(statuses) as ApplicationStatus[]).map((option) => (
          <button key={option} className="filter" type="button" aria-pressed={option === status} onClick={() => {
            setStatus(option);
            setCursor(null);
          }}>{statuses[option]}</button>
        ))}
      </div>
      {!data || data.items.length === 0
        ? <PanelFeedback error={error} onRetry={reload} empty={data ? `暂无${statuses[status]}申请` : undefined} />
        : (
          <div className="admin-list">
            {data.items.map((item) => (
              <article className="admin-item" key={item.id}>
                <Avatar src={item.avatarUrl} />
                <div className="admin-item-main">
                  <h3>{item.name}</h3>
                  <SiteUrl value={item.url} />
                  <p>{item.description}</p>
                  <span className="admin-meta">申请 #{item.id} · {formatDate(item.submittedAt)}</span>
                  {item.requestedCategory && <p>申请分类：{
                    categories?.find(({ code }) => code === item.requestedCategory)?.name ?? item.requestedCategory
                  }</p>}
                  {item.status === "PENDING"
                    ? <ReviewForm item={item} categories={categories} categoriesError={categoriesError} onExpired={onExpired}
                      onDone={(message) => { notify(message); reload(); }} />
                    : <p className="review-log">{statuses[item.status]}{item.reviewedAt ? ` · ${formatDate(item.reviewedAt)}` : ""}
                      {item.reviewNote && <span className="review-note">{item.reviewNote}</span>}
                    </p>}
                </div>
              </article>
            ))}
          </div>
        )}
      <PanelPagination cursor={cursor} nextCursor={data?.nextCursor ?? null} onChange={setCursor} />
    </section>
  );
}

function ReviewForm({ item, categories, categoriesError, onExpired, onDone }: {
  item: Application;
  categories?: Category[];
  categoriesError?: string;
  onExpired: () => void;
  onDone: (message: string) => void;
}) {
  const [pending, setPending] = useState(false);
  const [error, setError] = useState("");

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const submitter = (event.nativeEvent as SubmitEvent).submitter;
    if (!(submitter instanceof HTMLButtonElement)) return;
    const decision = submitter.value;
    const form = new FormData(event.currentTarget);
    const category = form.get("category");
    const selected = decision === "APPROVE" && typeof category === "string"
      ? (category ? [category] : []) : undefined;
    setPending(true);
    setError("");
    try {
      await api(`admin/applications/${item.id}/decision`, {
        method: "POST",
        data: { decision, note: String(form.get("note") ?? "").trim() || null, categories: selected },
      });
      onDone(decision === "APPROVE" ? `「${item.name}」已发布。` : `已驳回「${item.name}」的申请。`);
    } catch (error) {
      if (error instanceof ApiError && error.status === 409) {
        onDone("此申请已处理，列表已刷新。");
        return;
      }
      setError(mutationError(error, onExpired));
    } finally {
      setPending(false);
    }
  }

  return (
    <details className="review-details">
      <summary className="button button-secondary button-small">审核申请<ChevronDown size={16} aria-hidden /></summary>
      <form className="review-form" onSubmit={submit}>
        <div className="field">
          <label htmlFor={`note-${item.id}`}>审核备注 <span className="optional">可选</span></label>
          <textarea id={`note-${item.id}`} name="note" maxLength={500} rows={2} placeholder="记录审核意见" />
        </div>
        {categories && categories.length > 0 && (
          <fieldset className="review-categories">
            <legend>发布分类 <span className="optional">可选</span></legend>
            <label><input type="radio" name="category" value="" defaultChecked={!item.requestedCategory} />无分类</label>
            {categories.map((category) => <label key={category.code}>
              <input type="radio" name="category" value={category.code}
                defaultChecked={category.code === item.requestedCategory} />{category.name}
            </label>)}
          </fieldset>
        )}
        {categoriesError && <p className="message error-message" role="alert">{categoriesError}</p>}
        {error && <p className="message error-message" role="alert">{error}</p>}
        <div className="form-actions">
          <button className="button button-primary button-small" type="submit" disabled={pending} value="APPROVE">
            <Check size={16} aria-hidden />通过并发布
          </button>
          <button className="button button-secondary button-small" type="submit" disabled={pending} value="REJECT">
            <X size={16} aria-hidden />驳回申请
          </button>
          {pending && <span className="admin-meta" role="status">正在处理…</span>}
        </div>
      </form>
    </details>
  );
}
