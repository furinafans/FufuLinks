"use client";

import { ChevronDown, RefreshCw } from "lucide-react";
import { useState } from "react";
import { api } from "@/lib/browser-api";
import type { AiReviewHistory, Application } from "@/lib/contracts";
import { PanelFeedback, formatDate } from "./panel-utils";
import { mutationError, useResource } from "./use-resource";

const taskState = {
  QUEUED: "等待执行", RUNNING: "执行中", COMPLETED: "已结束", CANCELLED: "已取消",
};
const decisions = { PASS: "抽样通过", SUSPECTED: "存疑", ERROR: "执行失败" };
const riskNames: Record<string, string> = {
  ADULT_CONTENT: "色情违规内容",
  ILLEGAL_CONTENT: "违法内容",
  FRAUD: "诈骗",
  PHISHING: "钓鱼",
  MALWARE: "恶意软件",
  MALICIOUS_ADVERTISING: "恶意广告",
  PROMPT_INJECTION: "干扰审核的指令",
  OTHER_POLICY_RISK: "其他风险",
  SAMPLING_INCOMPLETE: "抽样不足",
  UNSAFE_NAVIGATION: "不安全的访问目标",
  PAGE_UNAVAILABLE: "页面不可读取",
};

type Props = { item: Application; onExpired: () => void; onQueued: () => void };

export function AiReviewDetails(props: Props) {
  const [open, setOpen] = useState(false);
  return (
    <details className="review-details" onToggle={(event) => setOpen(event.currentTarget.open)}>
      <summary className="button button-secondary button-small">AI 审核报告<ChevronDown size={16} aria-hidden /></summary>
      {open && <ReviewHistory {...props} />}
    </details>
  );
}

function ReviewHistory({ item, onExpired, onQueued }: Props) {
  const [revision, setRevision] = useState(0);
  const [busy, setBusy] = useState(false);
  const [actionError, setActionError] = useState("");
  const path = `admin/applications/${item.id}/ai-review`;
  const { data, error } = useResource<AiReviewHistory>(path, revision, onExpired);
  const reload = () => setRevision((value) => value + 1);

  async function retry() {
    setBusy(true);
    setActionError("");
    try {
      await api(path, { method: "POST" });
      onQueued();
    } catch (error) {
      setActionError(mutationError(error, onExpired));
    } finally {
      setBusy(false);
    }
  }

  if (!data) return <PanelFeedback error={error} onRetry={reload} />;

  return (
    <div className="review-form ai-review-report">
      {data.tasks.length ? data.tasks.map((task) => (
        <section className="ai-review-attempt" key={task.taskId}>
          <h4>{taskState[task.state]}{task.report && ` · ${decisions[task.report.decision]}`}</h4>
          <p className="admin-meta">{formatDate(task.finishedAt ?? task.createdAt)} · 已尝试 {task.attempts} 次</p>
          {task.report && <>
            <p>{task.report.summary}</p>
            {task.report.model && <p className="admin-meta">{task.report.model} · 规则 {task.report.rulesVersion}
              {task.report.durationMs > 0 && ` · ${(task.report.durationMs / 1000).toFixed(1)} 秒`}</p>}
            {task.report.visitedPages.length > 0 && <>
              <strong>已检查页面</strong>
              <ul>{task.report.visitedPages.map((page) => <li key={page}>{page}</li>)}</ul>
            </>}
            {task.report.findings.length > 0 && <>
              <strong>审核疑点</strong>
              <ul>{task.report.findings.map(({ type, page, detail }, index) => (
                <li key={index}><span>{riskNames[type] ?? type} · {detail}</span><small>{page}</small></li>
              ))}</ul>
            </>}
          </>}
        </section>
      )) : <p>暂无 AI 审核记录。</p>}
      {actionError && <p className="message error-message" role="alert">{actionError}</p>}
      <div className="form-actions">
        <button className="button button-secondary button-small" type="button" onClick={reload}>刷新报告</button>
        {data.enabled && item.status === "AI_SUSPECTED" && (
          <button className="button button-secondary button-small" type="button" disabled={busy} onClick={retry}>
            <RefreshCw size={15} aria-hidden />{busy ? "正在提交…" : "重新发起 AI 审核"}
          </button>
        )}
      </div>
    </div>
  );
}
