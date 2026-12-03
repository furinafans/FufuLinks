import type { Metadata } from "next";
import type { ReactNode } from "react";
import Link from "next/link";
import { Header } from "@/components/header";
import { fufulinksDocsUrl } from "@/lib/documentation";
import "@fontsource-variable/manrope";
import "@fontsource/noto-serif-sc/600.css";
import "./globals.css";

export const metadata: Metadata = {
  title: { default: "FufuLinks · 独立博客友链目录", template: "%s · FufuLinks" },
  description: "发现独立博客，提交你的小站。FufuLinks 是一份由人工审核的公共友链目录。",
};

export default function RootLayout({ children }: { children: ReactNode }) {
  return (
    <html lang="zh-CN">
      <body>
        <a className="skip-link" href="#main">跳到正文</a>
        <Header />
        <main id="main">{children}</main>
        <footer className="site-footer">
          <div className="wrap footer-inner">
            <span className="footer-name">FufuLinks</span>
            <nav aria-label="页脚导航">
              <Link href="/">友链目录</Link>
              <Link href="/snapshot">静态快照</Link>
              <Link href="/apply">提交申请</Link>
              <a href={fufulinksDocsUrl}>API 文档</a>
            </nav>
          </div>
        </footer>
      </body>
    </html>
  );
}
