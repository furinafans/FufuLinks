import type { Metadata } from "next";
import Link from "next/link";
import { ArrowLeft, CheckCircle2, Globe, Link2 } from "lucide-react";
import { backendData } from "@/lib/backend";
import type { Category } from "@/lib/contracts";
import { ApplyForm } from "./apply-form";

export const metadata: Metadata = { title: "提交申请" };

export const dynamic = "force-dynamic";

export default async function ApplyPage() {
  const categories = await backendData<Category[]>("/categories").catch(() => null);
  return (
    <div className="wrap inner-page">
      <Link className="back-link" href="/"><ArrowLeft size={16} aria-hidden />友链目录</Link>
      <div className="split-page">
        <div className="page-intro">
          <span className="intro-icon"><Link2 size={28} aria-hidden /></span>
          <h1>提交友链申请</h1>
          <p>从一个链接开始，把你的小站介绍给更多读者。</p>
          <div className="guide">
            <div><Globe size={20} aria-hidden /><span><strong>填写站点信息</strong><small>网址和头像使用可直接访问的 HTTP 或 HTTPS 地址。</small></span></div>
            <div><CheckCircle2 size={20} aria-hidden /><span><strong>等待人工审核</strong><small>通过审核后，站点会出现在公开的友链目录中。</small></span></div>
          </div>
        </div>
        <ApplyForm categories={categories} />
      </div>
    </div>
  );
}
