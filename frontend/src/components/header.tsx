"use client";

import { ArrowUpRight, Link2, ShieldCheck } from "lucide-react";
import Link from "next/link";
import { usePathname } from "next/navigation";

export function Header() {
  const path = usePathname();
  return (
    <header className="site-header">
      <div className="wrap header-inner">
        <Link href="/" className="brand" aria-label="FufuLinks 首页">
          <span className="brand-mark"><Link2 size={22} strokeWidth={2.5} aria-hidden /></span>
          <span>Fufu<span className="brand-accent">Links</span></span>
        </Link>
        <nav className="site-nav" aria-label="主导航">
          <Link href="/" aria-current={path === "/" ? "page" : undefined}>友链目录</Link>
          <Link href="/snapshot" aria-current={path === "/snapshot" ? "page" : undefined}>静态快照</Link>
          <Link href="/apply" aria-current={path === "/apply" ? "page" : undefined}>提交申请</Link>
        </nav>
        <Link href="/admin" className="staff-link" aria-current={path === "/admin" ? "page" : undefined}>
          <ShieldCheck size={16} aria-hidden />
          管理台
          <ArrowUpRight className="staff-arrow" size={14} aria-hidden />
        </Link>
      </div>
    </header>
  );
}
