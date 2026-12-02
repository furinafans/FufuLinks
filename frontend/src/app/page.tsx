import Image from "next/image";
import Link from "next/link";
import { ArrowDown, ArrowLeft, ArrowRight, ArrowUpRight, CircleAlert, FolderOpen, Layers3, Link2 } from "lucide-react";
import { LinkCard } from "@/components/card";
import { backendData, directoryPage } from "@/lib/backend";
import { pageCursor, queryString, type Category } from "@/lib/contracts";

type Search = { category?: string | string[]; cursor?: string | string[] };

export default async function DirectoryPage({ searchParams }: { searchParams: Promise<Search> }) {
  const search = await searchParams;
  const category = typeof search.category === "string" && search.category.length <= 48
    && /^[a-z0-9]+(?:-[a-z0-9]+)*$/.test(search.category) ? search.category : undefined;
  const cursor = pageCursor(typeof search.cursor === "string" ? search.cursor : undefined);

  const [directory, categories, stats] = await Promise.allSettled([
    directoryPage(queryString({ category, cursor })),
    backendData<Category[]>("/categories"),
    backendData<{ publishedLinks: number }>("/stats"),
  ]);
  const list = directory.status === "fulfilled" ? directory.value : null;
  const filters = categories.status === "fulfilled" ? categories.value : [];
  const count = stats.status === "fulfilled" ? stats.value.publishedLinks : null;
  const names = new Map(filters.map((item) => [item.code, item.name]));
  const categoryName = category ? names.get(category) ?? category : undefined;
  const listingHref = (code?: string, nextCursor?: string) =>
    `/${queryString({ category: code, cursor: nextCursor })}#directory`;

  return (
    <div className="wrap">
      <section className="directory-hero" aria-labelledby="home-title">
        <div className="hero-copy">
          <h1 id="home-title">独立博客，<br /><span>彼此相连。</span></h1>
          <p>发现值得常读的独立博客，<br className="mobile-break" />也把你的小站加入公共友链目录。</p>
          <div className="hero-actions">
            <a href="#directory" className="button button-primary">浏览友链 <ArrowDown size={17} aria-hidden /></a>
            <Link href="/apply" className="button button-secondary">提交申请 <ArrowUpRight size={17} aria-hidden /></Link>
          </div>
        </div>
        <div className="hero-art" aria-hidden="true">
          <Image src="/chain-studio.webp" alt="" fill unoptimized preload sizes="(max-width: 750px) 100vw, 55vw" />
        </div>
      </section>

      <section id="directory" className="directory" aria-labelledby="directory-title">
        <div className="section-head">
          <div>
            <h2 id="directory-title">友链目录</h2>
            <p>{categoryName ? `正在查看「${categoryName}」分类` : "按分类发现独立站点"}</p>
          </div>
          {count !== null && <span className="link-total"><Link2 size={16} aria-hidden />{count} 个已收录站点</span>}
        </div>
        <nav className="filters" aria-label="按分类筛选">
          <Link href={listingHref()} className="filter" aria-current={!category ? "true" : undefined}
            scroll={false}><Layers3 size={15} aria-hidden />全部分类</Link>
          {filters.map((item) => (
            <Link key={item.code} href={listingHref(item.code)} className="filter" scroll={false}
              aria-current={category === item.code ? "true" : undefined}>{item.name}</Link>
          ))}
        </nav>

        {!list ? (
          <div className="empty-state" role="status">
            <span className="state-icon"><CircleAlert size={26} aria-hidden /></span>
            <h3>友链服务暂时不可用</h3>
            <p>稍等片刻后，可以重新载入目录。</p>
            <a className="button button-secondary button-small" href={listingHref(category, cursor)}>重新载入</a>
          </div>
        ) : list.items.length === 0 ? (
          <div className="empty-state">
            <span className="state-icon"><FolderOpen size={26} aria-hidden /></span>
            <h3>{category ? "这个分类暂时没有友链" : "这一页暂时没有友链"}</h3>
            {category || cursor ? <Link href={listingHref()} className="button button-secondary button-small">查看全部友链</Link>
              : <Link href="/apply" className="button button-secondary button-small">提交申请</Link>}
          </div>
        ) : (
          <div className="links-grid">
            {list.items.map((item) => <LinkCard key={item.url} item={item}
              categoryName={item.category ? names.get(item.category) ?? item.category : undefined} />)}
          </div>
        )}
        {(cursor || list?.nextCursor) && (
          <nav className="pagination" aria-label="友链分页">
            {cursor && <Link className="button button-secondary button-small" href={listingHref(category)}>
              <ArrowLeft size={16} aria-hidden />第一页
            </Link>}
            {list?.nextCursor && <Link className="button button-secondary button-small" href={listingHref(category, list.nextCursor)}>
              下一页<ArrowRight size={16} aria-hidden />
            </Link>}
          </nav>
        )}
      </section>
    </div>
  );
}
