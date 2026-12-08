"use client";

import { ChevronDown, Send } from "lucide-react";
import { useId, useState, type FormEvent } from "react";
import { errorMessage } from "@/lib/browser-api";
import { getHttpUrl, type Category, type FFLink, type LinkSubmission } from "@/lib/contracts";

type LinkFormProps = {
  categories: Category[] | null;
  heading: string;
  description: string;
  submitLabel: string;
  emailHint?: string;
  allowWeight?: boolean;
  initialValues?: FFLink & { weight: number };
  onSubmit: (input: LinkSubmission, weight?: number) => Promise<void>;
  onCancel?: () => void;
  formatError?: (error: unknown) => string;
};

export function LinkForm({
  categories, heading, description: intro, submitLabel, emailHint, allowWeight = false, initialValues, onSubmit, onCancel,
  formatError = errorMessage,
}: LinkFormProps) {
  const id = useId();
  const [description, setDescription] = useState(initialValues?.desc ?? "");
  const [error, setError] = useState("");
  const [pending, setPending] = useState(false);
  const [tags, setTags] = useState<string[]>(initialValues?.tags ?? []);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (pending) return;
    const form = new FormData(event.currentTarget);
    const email = String(form.get("email") ?? "").trim();
    const input: LinkSubmission = {
      title: String(form.get("title") ?? "").trim(),
      siteurl: String(form.get("siteurl") ?? "").trim(),
      imgurl: String(form.get("imgurl") ?? "").trim(),
      desc: description.trim(),
      ...(tags.length ? { tags } : {}),
      ...(email ? { email } : {}),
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
      // 新增友链时权重可留空，编辑时保留并校验当前权重。
      await onSubmit(input, allowWeight ? Number(form.get("weight")) : undefined);
    } catch (error) {
      setError(formatError(error));
    } finally {
      setPending(false);
    }
  }

  return (
    <form className="surface form-panel" onSubmit={submit} aria-labelledby={`${id}-heading`}>
      <div className="form-heading">
        <h2 id={`${id}-heading`}>{heading}</h2>
        <p>{intro}</p>
      </div>
      <div className="field">
        <label htmlFor={`${id}-title`}>站点名称</label>
        <input id={`${id}-title`} name="title" required maxLength={100} placeholder="例：蓝屿札记"
          defaultValue={initialValues?.title} />
      </div>
      <div className="field">
        <label htmlFor={`${id}-siteurl`}>站点地址</label>
        <input id={`${id}-siteurl`} name="siteurl" required type="url" maxLength={2048}
          placeholder="https://blog.example.org/" defaultValue={initialValues?.siteurl} />
      </div>
      <div className="field">
        <label htmlFor={`${id}-imgurl`}>头像地址</label>
        <input id={`${id}-imgurl`} name="imgurl" required type="url" maxLength={2048}
          placeholder="https://blog.example.org/avatar.png" defaultValue={initialValues?.imgurl} />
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
        <div className="label-row"><label htmlFor={`${id}-desc`}>站点简介</label><span>{description.length} / 300</span></div>
        <textarea id={`${id}-desc`} name="desc" required maxLength={300} rows={4}
          placeholder="用一两句话介绍你的小站" value={description}
          onChange={(event) => setDescription(event.target.value)} />
      </div>
      {emailHint && <div className="field">
        <label htmlFor={`${id}-email`}>联系邮箱</label>
        <input id={`${id}-email`} name="email" type="email" autoComplete="email" maxLength={254}
          aria-describedby={`${id}-email-hint`} />
        <p id={`${id}-email-hint`} className="optional">{emailHint}</p>
      </div>}
      {allowWeight && <LinkWeightField defaultValue={initialValues?.weight ?? 0} disabled={pending} required={!!initialValues} />}
      {error && <p className="message error-message" role="alert">{error}</p>}
      <div className="form-actions">
        <button className="button button-primary submit-button" type="submit" disabled={pending}>
          {pending ? "正在提交…" : submitLabel} <Send size={16} aria-hidden />
        </button>
        {onCancel && <button className="button button-secondary" type="button" disabled={pending}
          onClick={onCancel}>取消</button>}
      </div>
    </form>
  );
}

export function LinkWeightField({ defaultValue, disabled, required }: {
  defaultValue: number;
  disabled?: boolean;
  required?: boolean;
}) {
  const id = useId();
  return (
    <div className="field">
      <label htmlFor={id}>排序权重</label>
      <input id={id} name="weight" type="number" step={1} min={-2_147_483_648} max={2_147_483_647}
        defaultValue={defaultValue} aria-describedby={`${id}-hint`} disabled={disabled} required={required} />
      <p id={`${id}-hint`} className="optional">数值越大，公开目录排序越靠前。</p>
    </div>
  );
}
