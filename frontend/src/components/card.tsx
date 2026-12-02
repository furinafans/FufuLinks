import { ArrowUpRight } from "lucide-react";
import { Avatar } from "@/components/avatar";
import { getHttpUrl, type FFLink } from "@/lib/contracts";

export function LinkCard({ item, labels }: { item: FFLink; labels: ReadonlyMap<string, string> }) {
  const url = getHttpUrl(item.siteurl);
  return (
    <article className="link-card">
      <Avatar key={item.imgurl} src={item.imgurl} />
      <div className="link-card-content">
        <h3>{item.title}</h3>
        {url && <span className="site-domain">{url.hostname}</span>}
        <p>{item.desc}</p>
        {!!item.tags?.length && (
          <ul className="link-tags" aria-label="站点标签">
            {item.tags.map((tag) => <li key={tag}>{labels.get(tag) ?? tag}</li>)}
          </ul>
        )}
      </div>
      {url && (
        <a className="card-visit" href={url.href} target="_blank" rel="noopener noreferrer"
          aria-label={`访问 ${item.title}（新标签页）`}>
          <span>访问站点</span><ArrowUpRight size={19} aria-hidden />
        </a>
      )}
    </article>
  );
}
