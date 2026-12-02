import type { Metadata } from "next";
import Link from "next/link";
import { ArrowLeft, BookOpen } from "lucide-react";
import styles from "./docs.module.css";

export const metadata: Metadata = { title: "FFLink API 文档" };

const apiOrigin = "https://links.furina.blog";

// 示例使用公开 API 域名，供博客配置和命令行直接使用。
const fireflyConfig = `remote: {
  enable: true,
  url: "${apiOrigin}/api/v1/links?limit=100",
  dynamic: true,
  cacheTTL: 300,
},`;

const responseExample = `[
  {
    "title": "独立博客",
    "imgurl": "https://blog.example.org/avatar.png",
    "desc": "记录技术与生活。",
    "siteurl": "https://blog.example.org/",
    "tags": ["technology"]
  }
]`;

export default function DocsPage() {
  return (
    <div className={`wrap inner-page ${styles.page}`}>
      <Link className="back-link" href="/snapshot"><ArrowLeft size={16} aria-hidden />友链快照</Link>
      <header className="snapshot-heading">
        <span className="intro-icon"><BookOpen size={27} aria-hidden /></span>
        <div>
          <h1>FFLink API 文档</h1>
          <p>在 Firefly 中订阅公共友链，或通过 HTTP 接口读取已发布的目录。</p>
        </div>
      </header>

      <nav className={styles.nav} aria-label="文档目录">
        <a href="#firefly">Firefly 接入</a>
        <a href="#endpoints">公开接口</a>
        <a href="#pagination">筛选与分页</a>
        <a href="#format">响应格式</a>
      </nav>

      <section className={`surface ${styles.section}`} id="firefly" aria-labelledby="firefly-heading">
        <h2 id="firefly-heading">在 Firefly 中动态订阅</h2>
        <p>在支持远程 FFLink 的 Firefly 站点中，打开 <code>src/config/friendsConfig.ts</code>，在 <code>friendsPageConfig</code> 中设置 <code>remote</code>。</p>
        <pre><code>{fireflyConfig}</code></pre>
        <p><code>dynamic</code> 开启浏览器刷新，<code>cacheTTL</code> 以秒为单位。需要完整目录的静态配置时，可在 <Link href="/snapshot">友链快照</Link> 中查询全部友链并导出。</p>
      </section>

      <section className={`surface ${styles.section}`} id="endpoints" aria-labelledby="endpoints-heading">
        <h2 id="endpoints-heading">公开接口</h2>
        <p>基址为 <code>{apiOrigin}</code>。读取接口无需登录，支持浏览器跨域请求。</p>
        <dl className={styles.details}>
          <div><dt><code>GET /api/v1/links</code></dt><dd>按友链 ID 倒序读取已发布友链，支持分页与标签筛选。</dd></div>
          <div><dt><code>GET /api/v1/links/{"{id}"}</code></dt><dd>按正整数 ID 查询一条已发布友链。找不到时返回 HTTP 404。</dd></div>
          <div><dt><code>GET /api/v1/categories</code></dt><dd>读取标签列表。每项包含 <code>code</code>（编码）和 <code>name</code>（名称）。</dd></div>
          <div><dt><code>GET /api/v1/stats</code></dt><dd>读取已发布友链总数，字段为 <code>publishedLinks</code>。</dd></div>
          <div><dt><code>POST /api/v1/applications</code></dt><dd>提交 FFLink 字段，可选填联系邮箱 <code>email</code>，最多 254 个字符。成功返回 HTTP 201 和含 <code>id</code>、<code>status: PENDING</code> 的回执。重复申请返回 HTTP 409。也可使用<Link href="/apply">申请表单</Link>。</dd></div>
        </dl>
      </section>

      <section className={`surface ${styles.section}`} id="pagination" aria-labelledby="pagination-heading">
        <h2 id="pagination-heading">筛选与分页</h2>
        <dl className={styles.details}>
          <div><dt><code>limit</code></dt><dd>每页条数，默认 20，可填 1 至 100 的整数。</dd></div>
          <div><dt><code>category</code></dt><dd>按标签编码筛选，区分大小写，匹配友链 <code>tags</code> 中的任一标签。</dd></div>
          <div><dt><code>cursor</code></dt><dd>首页省略。下一页沿用原筛选条件，并将上一页的 <code>X-Next-Cursor</code> 响应头填入此参数。最后一页省略该响应头。</dd></div>
        </dl>
        <p>以下命令会显示首页数据及响应头。</p>
        <pre><code>{`curl -i "${apiOrigin}/api/v1/links?limit=20"`}</code></pre>
      </section>

      <section className={`surface ${styles.section}`} id="format" aria-labelledby="format-heading">
        <h2 id="format-heading">响应格式</h2>
        <p>列表接口返回 FFLink 数组，空页返回 <code>[]</code>。详情接口返回单个 FFLink 对象。</p>
        <dl className={styles.details}>
          <div><dt><code>title</code>、<code>desc</code></dt><dd>必填，分别为站点名称和简介。</dd></div>
          <div><dt><code>imgurl</code>、<code>siteurl</code></dt><dd>必填，分别为头像和站点的 HTTP 或 HTTPS 地址。</dd></div>
          <div><dt><code>tags</code></dt><dd>可选，标签编码数组。提交申请时最多填写 10 个已登记的标签。</dd></div>
        </dl>
        <pre><code>{responseExample}</code></pre>
        <p>参数或请求内容无效时返回 HTTP 400。错误响应提供 <code>status</code> 和 <code>detail</code>。</p>
      </section>
    </div>
  );
}
