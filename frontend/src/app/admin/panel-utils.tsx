import { ArrowLeft, ArrowRight, ArrowUpRight } from "lucide-react";
import { getHttpUrl } from "@/lib/contracts";

const dateFormat = new Intl.DateTimeFormat("zh-CN", { dateStyle: "medium", timeStyle: "short" });

export function formatDate(value: string) {
  // 后端时间使用 UTC，部分响应字段没有显式时区后缀。
  const instant = new Date(value.endsWith("Z") ? value : `${value}Z`);
  return Number.isNaN(instant.getTime()) ? value : dateFormat.format(instant);
}

export function SiteUrl({ value }: { value: string }) {
  const url = getHttpUrl(value);
  if (!url) return <span className="site-domain">{value}</span>;
  return <a className="admin-site-url" href={url.href} target="_blank" rel="noopener noreferrer">
    {value}<ArrowUpRight size={15} aria-hidden />
  </a>;
}

export function PanelPagination({ cursor, nextCursor, onChange }: {
  cursor: number | null;
  nextCursor: number | null;
  onChange: (cursor: number | null) => void;
}) {
  if (!cursor && !nextCursor) return null;
  return (
    <nav aria-label="管理列表分页" className="pagination">
      {cursor && <button className="button button-secondary button-small" type="button" onClick={() => onChange(null)}>
        <ArrowLeft size={16} aria-hidden />第一页
      </button>}
      {nextCursor && <button className="button button-secondary button-small" type="button" onClick={() => onChange(nextCursor)}>
        下一页<ArrowRight size={16} aria-hidden />
      </button>}
    </nav>
  );
}

export function PanelFeedback({ error, onRetry, empty }: { error?: string; onRetry: () => void; empty?: string }) {
  if (error) return <div className="panel-feedback" role="status">
    <p>{error}</p><button className="button button-secondary button-small" type="button" onClick={onRetry}>重试</button>
  </div>;
  return <div className="panel-feedback" role="status">{empty ?? "正在加载…"}</div>;
}
