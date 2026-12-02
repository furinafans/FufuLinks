"use client";

import { Pencil, Plus } from "lucide-react";
import { useState, type FormEvent } from "react";
import { api } from "@/lib/browser-api";
import type { Category } from "@/lib/contracts";
import { PanelFeedback } from "./panel-utils";
import { mutationError, type AdminActions } from "./use-resource";

type Props = AdminActions & {
  categories?: Category[];
  resourceError?: string;
  onUpdate: () => void;
};

export function CategoriesPanel({ categories, resourceError, onUpdate, notify, onExpired }: Props) {
  const [editing, setEditing] = useState<string | null>(null);
  const [pending, setPending] = useState(false);
  const [feedback, setFeedback] = useState<{ key: string | null; message: string }>();

  async function save(event: FormEvent<HTMLFormElement>, category?: Category) {
    event.preventDefault();
    const formElement = event.currentTarget;
    const form = new FormData(formElement);
    const name = String(form.get("name") ?? "").trim();
    const key = category?.code ?? null;
    setFeedback(undefined);
    if (!name) {
      setFeedback({ key, message: "请填写分类名称。" });
      return;
    }
    setPending(true);
    try {
      await api(category ? `admin/categories/${category.code}` : "admin/categories", {
        method: category ? "PATCH" : "POST",
        data: category ? { name } : { name, slug: String(form.get("slug") ?? "").trim() },
      });
      formElement.reset();
      setEditing(null);
      notify(category ? `分类已改名为「${name}」。` : `已添加分类「${name}」。`);
      onUpdate();
    } catch (error) {
      setFeedback({ key, message: mutationError(error, onExpired) });
    } finally {
      setPending(false);
    }
  }

  return (
    <section className="surface admin-panel" aria-labelledby="categories-title">
      <div className="panel-header"><h2 id="categories-title">分类管理</h2></div>
      <form className="category-create" onSubmit={(event) => save(event)}>
        <div className="field">
          <label htmlFor="category-name">分类名称</label>
          <input id="category-name" name="name" maxLength={80} placeholder="例：独立博客" required />
        </div>
        <div className="field">
          <label htmlFor="category-slug">分类标识</label>
          <input id="category-slug" name="slug" maxLength={48} pattern="[a-z0-9]+(?:-[a-z0-9]+)*"
            title="小写字母、数字和连字符" placeholder="independent-blog" required />
        </div>
        <button className="button button-primary" type="submit" disabled={pending}>
          <Plus size={17} aria-hidden />添加分类
        </button>
      </form>
      {feedback?.key === null && <p className="message error-message" role="alert">{feedback.message}</p>}
      {!categories || categories.length === 0
        ? <PanelFeedback error={resourceError} onRetry={onUpdate} empty={categories ? "暂无分类" : undefined} />
        : (
          <ul className="category-list">
            {categories.map((category) => (
              <li key={category.code} className="category-row">
                {editing === category.code ? (
                  <form className="category-edit" onSubmit={(event) => save(event, category)}>
                    <div className="field">
                      <label htmlFor={`category-${category.code}`}>修改分类名称</label>
                      <input id={`category-${category.code}`} name="name" defaultValue={category.name} maxLength={80} required />
                    </div>
                    {feedback?.key === category.code && <p className="message error-message" role="alert">{feedback.message}</p>}
                    <div className="form-actions">
                      <button className="button button-primary button-small" type="submit" disabled={pending}>保存</button>
                      <button className="button button-secondary button-small" type="button" disabled={pending}
                        onClick={() => { setEditing(null); setFeedback(undefined); }}>取消</button>
                    </div>
                  </form>
                ) : <>
                  <div><strong>{category.name}</strong><code>{category.code}</code></div>
                  <button className="button button-secondary button-small" type="button" disabled={pending}
                    onClick={() => { setEditing(category.code); setFeedback(undefined); }}>
                    <Pencil size={15} aria-hidden />改名
                  </button>
                </>}
              </li>
            ))}
          </ul>
        )}
    </section>
  );
}
