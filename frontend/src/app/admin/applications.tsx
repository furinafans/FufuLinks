"use client";

import { Check, ChevronDown, X } from "lucide-react";
import { useState, type FormEvent } from "react";
import { Avatar } from "@/components/avatar";
import { api, ApiError } from "@/lib/browser-api";
import { queryString, type Application, type ApplicationStatus, type Category, type Page } from "@/lib/contracts";
import { PanelFeedback, PanelPagination, SiteUrl, formatDate } from "./panel-utils";
import { AiReviewDetails } from "./ai-review-details";
import { mutationError, useResource, type AdminActions } from "./use-resource";

const statuses: Record<ApplicationStatus, string> = {
  PENDING: "待审核",
  AI_REVIEWING: "AI 初审中",
  AI_SUSPECTED: "AI 初审存疑",
  APPROVED: "已通过",
  REJECTED: "已驳回",
};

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
      <div className="panel-header">
        <h2 id="queue-title">申请列表</h2>
        <button className="button button-secondary button-small" type="button" onClick={reload}>刷新列表</button>
      </div>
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
                  {item.requestedTags.length > 0 && <p>申请标签：{item.requestedTags.map((tag) =>
                    categories?.find(({ code }) => code === tag)?.name ?? tag).join("、")}</p>}
                  {["PENDING", "AI_REVIEWING", "AI_SUSPECTED"].includes(item.status)
                    ? <ReviewForm item={item} categories={categories} categoriesError={categoriesError} onExpired={onExpired}
                      onDone={(message) => { notify(message); reload(); }} />
                    : <p className="review-log">{statuses[item.status]}{item.reviewedAt ? ` · ${formatDate(item.reviewedAt)}` : ""}
                      {item.reviewSource && <span className="admin-meta"> · {item.reviewSource === "AI" ? "AI 审核" : "人工审核"}（{item.reviewSource}）</span>}
                      {item.reviewNote && <span className="review-note">{item.reviewNote}</span>}
                    </p>}
                  <AiReviewDetails item={item} onExpired={onExpired} onQueued={() => {
                    notify(`已为「${item.name}」重新发起 AI 审核。`);
                    setStatus("AI_REVIEWING");
                    setCursor(null);
                    reload();
                  }} />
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
    const selected = decision === "APPROVE" && categories?.length ? form.getAll("tags") : undefined;
    if (selected && selected.length > 10) {
      setError("最多可以分配 10 个标签。");
      return;
    }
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
            <legend>发布标签 <span className="optional">可选</span></legend>
            {categories.map((category) => <label key={category.code}>
              <input type="checkbox" name="tags" value={category.code}
                defaultChecked={item.requestedTags.includes(category.code)} />{category.name}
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
