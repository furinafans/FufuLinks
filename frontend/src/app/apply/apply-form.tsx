"use client";

import { ArrowRight, ChevronDown, CircleCheck, Send } from "lucide-react";
import Link from "next/link";
import { useState, type FormEvent } from "react";
import { api, errorMessage } from "@/lib/browser-api";
import { getHttpUrl, type Category, type FFLink, type Receipt } from "@/lib/contracts";

export function ApplyForm({ categories }: { categories: Category[] | null }) {
  const [description, setDescription] = useState("");
  const [receipt, setReceipt] = useState<Receipt>();
  const [error, setError] = useState("");
  const [pending, setPending] = useState(false);
  const [tags, setTags] = useState<string[]>([]);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const input: FFLink = {
      title: String(form.get("title") ?? "").trim(),
      siteurl: String(form.get("siteurl") ?? "").trim(),
      imgurl: String(form.get("imgurl") ?? "").trim(),
      desc: description.trim(),
      ...(tags.length ? { tags } : {}),
    };
    setError("");
    if (!input.title || !input.desc) {
      setError("请填写站点名称和简介。");
      return;
    }
    if (!getHttpUrl(input.siteurl) || !getHttpUrl(input.imgurl)) {
      setError("站点地址和头像地址需要以 http:// 或 https:// 开头。");
      return;
    }
    setPending(true);
    try {
      setReceipt(await api<Receipt>("public/applications", { method: "POST", data: input }));
    } catch (error) {
      setError(errorMessage(error));
    } finally {
      setPending(false);
    }
  }

  if (receipt) {
    return (
      <div className="surface apply-success" role="status">
        <span className="state-icon success-icon"><CircleCheck size={32} aria-hidden /></span>
        <h2>申请已提交</h2>
        <p>申请编号 <strong>#{receipt.id}</strong>，目前等待人工审核。</p>
        <div className="form-actions">
          <Link href="/" className="button button-primary">回到目录<ArrowRight size={16} aria-hidden /></Link>
          <button className="button button-secondary" type="button" onClick={() => {
            setDescription("");
            setTags([]);
            setReceipt(undefined);
          }}>再提交一个</button>
        </div>
      </div>
    );
  }

  return (
    <form className="surface form-panel" onSubmit={submit}>
      <div className="form-heading">
        <h2>站点信息</h2>
        <p>以下信息将在友链通过审核后对外公开。</p>
      </div>
      <div className="field">
        <label htmlFor="title">站点名称</label>
        <input id="title" name="title" required maxLength={100} placeholder="例：蓝屿札记" />
      </div>
      <div className="field">
        <label htmlFor="siteurl">站点地址</label>
        <input id="siteurl" name="siteurl" required type="url" maxLength={2048} placeholder="https://blog.example.org/" />
      </div>
      <div className="field">
        <label htmlFor="imgurl">头像地址</label>
        <input id="imgurl" name="imgurl" required type="url" maxLength={2048} placeholder="https://blog.example.org/avatar.png" />
      </div>
      <fieldset className="tag-picker">
        <legend>标签 <span className="optional">可选，最多 10 个</span></legend>
        {categories?.length ? <details>
          <summary>{tags.length ? `已选择 ${tags.length} 个标签` : "选择标签"}<ChevronDown size={16} aria-hidden /></summary>
          <div className="tag-options">
            {categories.map(({ code, name }) => {
              const checked = tags.includes(code);
              return <label key={code}>
                <input type="checkbox" checked={checked} disabled={!checked && tags.length >= 10}
                  onChange={() => setTags((current) => checked ? current.filter((tag) => tag !== code) : [...current, code])} />
                {name}
              </label>;
            })}
          </div>
        </details> : <p className="optional">{categories ? "暂无可选标签" : "暂时无法加载标签"}</p>}
      </fieldset>
      <div className="field">
        <div className="label-row"><label htmlFor="desc">站点简介</label><span>{description.length} / 300</span></div>
        <textarea id="desc" name="desc" required maxLength={300} rows={4}
          placeholder="用一两句话介绍你的小站" value={description}
          onChange={(event) => setDescription(event.target.value)} />
      </div>
      {error && <p className="message error-message" role="alert">{error}</p>}
      <button className="button button-primary submit-button" type="submit" disabled={pending}>
        {pending ? "正在提交…" : "提交申请"} <Send size={16} aria-hidden />
      </button>
    </form>
  );
}
