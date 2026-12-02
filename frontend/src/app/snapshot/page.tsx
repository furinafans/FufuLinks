import type { Metadata } from "next";
import Link from "next/link";
import { ArrowLeft, Layers3 } from "lucide-react";
import { SnapshotWorkspace } from "./workspace";

export const metadata: Metadata = { title: "友链快照" };

export default function SnapshotPage() {
  return (
    <div className="wrap inner-page snapshot-page">
      <Link className="back-link" href="/"><ArrowLeft size={16} aria-hidden />友链目录</Link>
      <div className="snapshot-heading">
        <span className="intro-icon"><Layers3 size={27} aria-hidden /></span>
        <div>
          <h1>友链快照</h1>
          <p>查询公共库、勾选想保留的站点，生成可直接粘贴到 Firefly 的配置。</p>
        </div>
      </div>
      <SnapshotWorkspace />
    </div>
  );
}
