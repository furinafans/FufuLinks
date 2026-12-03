"use client";

import { ArrowLeft, ArrowRight, ArrowUpRight, BookOpen, Braces, Clipboard, Download, Globe, RefreshCw, Search } from "lucide-react";
import Link from "next/link";
import { useEffect, useMemo, useRef, useState } from "react";
import { Avatar } from "@/components/avatar";
import { fufulinksDocsUrl } from "@/lib/documentation";
import { exportFireflyConfig } from "@/lib/firefly";
import {
  COOLDOWN_KEY, QUERY_COOLDOWN_MS, loadSnapshot, queryAllLinks, rememberDeadline, saveSnapshot,
  storedDeadline, type Snapshot,
} from "@/lib/snapshot";

const ROWS_PER_PAGE = 25;
const formatDate = new Intl.DateTimeFormat("zh-CN", {
  dateStyle: "medium",
  timeStyle: "short",
});

export function SnapshotWorkspace() {
  const [snapshot, setSnapshot] = useState<Snapshot | null>(null);
  const [ready, setReady] = useState(false);
  const [pending, setPending] = useState(false);
  const [progress, setProgress] = useState(0);
  const [deadline, setDeadline] = useState(0);
  const [now, setNow] = useState(0);
  const [queryMessage, setQueryMessage] = useState("");
  const [queryError, setQueryError] = useState("");
  const [excluded, setExcluded] = useState<Set<string>>(() => new Set());
  const [search, setSearch] = useState("");
  const [page, setPage] = useState(0);
  const [exportOpen, setExportOpen] = useState(false);
  const [copyMessage, setCopyMessage] = useState("");
  const request = useRef<AbortController | null>(null);
  const fallbackDeadline = useRef(0);
  const exportText = useRef<HTMLTextAreaElement>(null);
  const seconds = Math.max(0, Math.ceil((deadline - now) / 1000));

  useEffect(() => {
    let active = true;
    const syncDeadline = () => {
      setNow(Date.now());
      setDeadline(Math.max(fallbackDeadline.current, storedDeadline()));
    };
    const syncTab = (event: StorageEvent) => {
      if (event.key === COOLDOWN_KEY || event.key === null) syncDeadline();
    };
    syncDeadline();
    window.addEventListener("storage", syncTab);
    loadSnapshot().catch(() => null).then((value) => {
      if (active) {
        setSnapshot(value);
        setReady(true);
      }
    });
    return () => {
      active = false;
      request.current?.abort();
      window.removeEventListener("storage", syncTab);
    };
  }, []);

  useEffect(() => {
    if (!deadline) return;
    const currentTime = Date.now();
    if (deadline <= currentTime) {
      setNow(currentTime);
      return;
    }
    const timer = window.setInterval(() => {
      const time = Date.now();
      setNow(time);
      if (time >= deadline) window.clearInterval(timer);
    }, 250);
    return () => window.clearInterval(timer);
  }, [deadline]);

  const selected = useMemo(() => snapshot?.items.filter((item) => !excluded.has(item.siteurl)) ?? [], [snapshot, excluded]);
  const filtered = useMemo(() => {
    const query = search.trim().toLowerCase();
    return snapshot?.items.filter((item) => !query
      || [item.title, item.siteurl, item.desc, ...(item.tags ?? [])].some((part) => part.toLowerCase().includes(query))) ?? [];
  }, [snapshot, search]);
  const lastPage = Math.max(0, Math.ceil(filtered.length / ROWS_PER_PAGE) - 1);
  const pageIndex = Math.min(page, lastPage);
  const rowStart = pageIndex * ROWS_PER_PAGE;
  // API 按 id 倒序返回，导出时反转以保留目录的原始收录顺序。
  const config = useMemo(() => exportOpen ? exportFireflyConfig([...selected].reverse()) : "", [exportOpen, selected]);

  async function query() {
    if (request.current) return;
    const controller = new AbortController();
    request.current = controller;
    setPending(true);
    setQueryError("");
    setQueryMessage("");
    setProgress(0);

    const run = async () => {
      if (controller.signal.aborted) return;
      const start = Date.now();
      const nextAllowed = Math.max(fallbackDeadline.current, storedDeadline());
      setNow(start);
      if (nextAllowed > start) {
        setDeadline(nextAllowed);
        return;
      }

      const next = start + QUERY_COOLDOWN_MS;
      fallbackDeadline.current = next;
      rememberDeadline(next);
      setDeadline(next);
      // 只有全部分页完成后才替换上一次成功的快照。
      const items = await queryAllLinks(controller.signal, setProgress);
      const value = { fetchedAt: Date.now(), items };
      setSnapshot(value);
      setExcluded(new Set());
      setPage(0);
      setExportOpen(false);
      setCopyMessage("");
      setQueryMessage(`查询完成，共 ${items.length} 条友链。`);
      try {
        await saveSnapshot(value);
      } catch {
        setQueryMessage(`查询完成，共 ${items.length} 条友链。浏览器存储不可用，本次结果仍可在此页导出。`);
      }
    };

    try {
      if (navigator.locks) {
        await navigator.locks.request(COOLDOWN_KEY, { ifAvailable: true }, async (lock) => {
          if (lock) await run();
          else setQueryMessage("当前浏览器的另一个标签页正在查询。");
        });
      } else {
        await run();
      }
    } catch {
      if (!controller.signal.aborted) {
        setQueryError(snapshot ? "查询失败，已保留上次成功的快照。" : "查询失败，请在冷却结束后重试。");
      }
    } finally {
      request.current = null;
      if (!controller.signal.aborted) setPending(false);
    }
  }

  function toggle(url: string) {
    setCopyMessage("");
    setExcluded((current) => {
      const updated = new Set(current);
      if (updated.has(url)) updated.delete(url);
      else updated.add(url);
      return updated;
    });
  }

  async function copy() {
    try {
      await navigator.clipboard.writeText(config);
      setCopyMessage("配置已复制。");
    } catch {
      exportText.current?.focus();
      exportText.current?.select();
      setCopyMessage("已选中配置，可以手动复制。");
    }
  }

  return (
    <>
      <div className="snapshot-modes">
        <section className="surface snapshot-mode" aria-labelledby="dynamic-mode">
          <span className="state-icon"><Globe size={22} aria-hidden /></span>
          <div>
            <h2 id="dynamic-mode">动态订阅</h2>
            <p>博客通过 FFLink API 持续读取公共目录。</p>
            <a className="back-link" href={fufulinksDocsUrl}>
              <BookOpen size={15} aria-hidden />查看 FFLink API 文档
            </a>
          </div>
        </section>
        <section className="surface snapshot-mode" aria-labelledby="static-mode">
          <span className="state-icon"><Download size={22} aria-hidden /></span>
          <div>
            <h2 id="static-mode">静态快照</h2>
            <p>每 30 秒可查询一次。结果保存在当前浏览器。</p>
            <button className="button button-primary button-small" type="button" onClick={query}
              disabled={!ready || pending || seconds > 0}>
              <RefreshCw size={16} aria-hidden />
              {pending ? "正在查询…" : seconds > 0 ? `${seconds} 秒后可再次查询` : "查询全部友链"}
            </button>
          </div>
        </section>
      </div>
      {pending && <p className="snapshot-notice" role="status">正在获取完整目录，已读取 {progress} 条。</p>}
      {queryMessage && <p className="message success-message snapshot-notice" role="status">{queryMessage}</p>}
      {queryError && <p className="message error-message snapshot-notice" role="alert">{queryError}</p>}
      {snapshot && (
        <section className="surface snapshot-results" aria-labelledby="snapshot-results">
          <div className="section-head">
            <div>
              <h2 id="snapshot-results">查询结果</h2>
              <p>{formatDate.format(snapshot.fetchedAt)} · 共 {snapshot.items.length} 条 · 已选 {selected.length} 条</p>
            </div>
            <button className="button button-primary" type="button" onClick={() => {
              setExportOpen(true);
              setCopyMessage("");
              window.requestAnimationFrame(() => exportText.current?.focus());
            }}><Braces size={17} aria-hidden />导出 Firefly 配置</button>
          </div>
          {snapshot.items.length > 0 && (
            <div className="snapshot-toolbar">
              <div className="snapshot-search">
                <Search size={17} aria-hidden />
                <input type="search" aria-label="搜索快照" placeholder="搜索查询结果" value={search}
                  onChange={(event) => { setSearch(event.target.value); setPage(0); }} />
              </div>
              <div className="form-actions">
                <button className="button button-secondary button-small" type="button" onClick={() => {
                  setExcluded(new Set());
                  setCopyMessage("");
                }}>全选结果</button>
                <button className="button button-secondary button-small" type="button" onClick={() => {
                  setExcluded(new Set(snapshot.items.map((item) => item.siteurl)));
                  setCopyMessage("");
                }}>清空选择</button>
              </div>
            </div>
          )}
          {filtered.length ? (
            <ul className="snapshot-list">
              {filtered.slice(rowStart, rowStart + ROWS_PER_PAGE).map((item) => (
                <li key={item.siteurl}>
                  <input type="checkbox" aria-label={`导出 ${item.title}`} checked={!excluded.has(item.siteurl)}
                    onChange={() => toggle(item.siteurl)} />
                  <Avatar src={item.imgurl} />
                  <div className="snapshot-item">
                    <a href={item.siteurl} target="_blank" rel="noopener noreferrer">
                      {item.title}<ArrowUpRight size={14} aria-hidden />
                    </a>
                    <span>{item.siteurl}</span>
                    <p>{item.desc}</p>
                    {!!item.tags?.length && <ul className="link-tags">{item.tags.map((tag) => <li key={tag}>{tag}</li>)}</ul>}
                  </div>
                </li>
              ))}
            </ul>
          ) : <p className="panel-feedback">{snapshot.items.length > 0 ? "没有匹配的友链。" : "公共库当前没有已发布的友链。"}</p>}
          {lastPage > 0 && <nav className="pagination" aria-label="快照分页">
            <button className="button button-secondary button-small" type="button" disabled={pageIndex === 0}
              onClick={() => setPage(pageIndex - 1)}><ArrowLeft size={15} aria-hidden />上一页</button>
            <span className="snapshot-page-count">{pageIndex + 1} / {lastPage + 1}</span>
            <button className="button button-secondary button-small" type="button" disabled={pageIndex === lastPage}
              onClick={() => setPage(pageIndex + 1)}>下一页<ArrowRight size={15} aria-hidden /></button>
          </nav>}
          {exportOpen && (
            <div className="snapshot-export">
              <div className="section-head">
                <div>
                  <h3>Firefly 配置</h3>
                  <p>复制后替换 <code>src/config/friendsConfig.ts</code> 中的 <code>friendsConfig</code> 声明。</p>
                </div>
                <button className="button button-secondary button-small" type="button" onClick={copy}>
                  <Clipboard size={16} aria-hidden />复制配置
                </button>
              </div>
              <textarea ref={exportText} aria-label="Firefly 配置" readOnly spellCheck={false} value={config} rows={9} />
              {copyMessage && <p role="status" className="snapshot-copy-message">{copyMessage}</p>}
            </div>
          )}
        </section>
      )}
    </>
  );
}
