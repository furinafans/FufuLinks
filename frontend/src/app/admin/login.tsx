"use client";

import { ArrowRight } from "lucide-react";
import { useRouter } from "next/navigation";
import { useState, type FormEvent } from "react";
import { api, errorMessage } from "@/lib/browser-api";

export function AdminLogin() {
  const router = useRouter();
  const [pending, setPending] = useState(false);
  const [error, setError] = useState("");

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    setPending(true);
    setError("");
    try {
      await api("admin/login", {
        method: "POST",
        data: { username: String(form.get("username") ?? "").trim(), password: form.get("password") },
      });
      router.refresh();
    } catch (error) {
      setPending(false);
      setError(errorMessage(error));
    }
  }

  return (
    <form className="login-form" onSubmit={submit}>
      <div className="field">
        <label htmlFor="username">管理员账号</label>
        <input id="username" name="username" autoComplete="username" maxLength={64} required />
      </div>
      <div className="field">
        <label htmlFor="password">密码</label>
        <input id="password" name="password" autoComplete="current-password" type="password" maxLength={72} required />
      </div>
      {error && <p className="message error-message" role="alert">{error}</p>}
      <button className="button button-primary" type="submit" disabled={pending}>
        {pending ? "正在登录…" : "登录管理台"}<ArrowRight size={17} aria-hidden />
      </button>
    </form>
  );
}
