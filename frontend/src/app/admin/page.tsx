import type { Metadata } from "next";
import { cookies } from "next/headers";
import { ShieldCheck } from "lucide-react";
import { ADMIN_COOKIE } from "@/lib/backend";
import { AdminLogin } from "./login";
import { Dashboard } from "./dashboard";

export const metadata: Metadata = { title: "管理台", robots: { index: false, follow: false } };

export default async function AdminPage() {
  const token = (await cookies()).get(ADMIN_COOKIE);
  if (token) return <Dashboard />;

  return (
    <div className="wrap login-page">
      <div className="surface login-panel">
        <span className="intro-icon"><ShieldCheck size={26} aria-hidden /></span>
        <div className="form-heading">
          <h1>管理员登录</h1>
          <p>登录后审核友链申请、维护分类和管理已发布的站点。</p>
        </div>
        <AdminLogin />
      </div>
    </div>
  );
}
