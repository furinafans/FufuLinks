"use client";

import { ArrowRight, CircleCheck } from "lucide-react";
import Link from "next/link";
import { useState } from "react";
import { LinkForm } from "@/components/link-form";
import { api } from "@/lib/browser-api";
import type { Category, LinkSubmission, Receipt } from "@/lib/contracts";

export function ApplyForm({ categories }: { categories: Category[] | null }) {
  const [receipt, setReceipt] = useState<Receipt>();

  async function submit(input: LinkSubmission) {
    setReceipt(await api<Receipt>("public/applications", { method: "POST", data: input }));
  }

  if (receipt) {
    return (
      <div className="surface apply-success" role="status">
        <span className="state-icon success-icon"><CircleCheck size={32} aria-hidden /></span>
        <h2>申请已提交</h2>
        <p>申请编号 <strong>#{receipt.id}</strong>，目前等待人工审核。</p>
        <div className="form-actions">
          <Link href="/" className="button button-primary">回到目录<ArrowRight size={16} aria-hidden /></Link>
          <button className="button button-secondary" type="button" onClick={() => setReceipt(undefined)}>
            再提交一个
          </button>
        </div>
      </div>
    );
  }

  return (
    <LinkForm categories={categories} heading="站点信息" description="站点信息将在友链通过审核后对外公开。"
      submitLabel="提交申请" onSubmit={submit} emailHint="选填，推荐填写，以便管理员在必要时与你取得联系。" />
  );
}
