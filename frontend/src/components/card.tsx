import { ArrowUpRight } from "lucide-react";
import { Avatar } from "@/components/avatar";
import { getHttpUrl, type FFLink } from "@/lib/contracts";

export function LinkCard({ item, categoryName }: { item: FFLink; categoryName?: string }) {
  const url = getHttpUrl(item.url);
  return (
    <article className="link-card">
      <Avatar key={item.avatar} src={item.avatar} />
      <div className="link-card-content">
        <h3>{item.name}</h3>
        {url && <span className="site-domain">{url.hostname}</span>}
        <p>{item.description}</p>
        {categoryName && (
          <ul className="link-tags" aria-label="站点分类">
            <li>{categoryName}</li>
          </ul>
        )}
      </div>
      {url && (
        <a className="card-visit" href={url.href} target="_blank" rel="noopener noreferrer"
          aria-label={`访问 ${item.name}（新标签页）`}>
          <span>访问站点</span><ArrowUpRight size={19} aria-hidden />
        </a>
      )}
    </article>
  );
}
