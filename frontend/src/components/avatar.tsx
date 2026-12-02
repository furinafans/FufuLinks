"use client";

import { Globe } from "lucide-react";
import { getHttpUrl } from "@/lib/contracts";

export function Avatar({ src }: { src: string }) {
  const url = getHttpUrl(src);
  return (
    <span className="site-avatar" aria-hidden="true">
      <Globe size={23} strokeWidth={1.7} />
      {url && (
        // 投稿头像来自独立站点，浏览器直接加载并在失败时显示站点占位图。
        // eslint-disable-next-line @next/next/no-img-element
        <img src={url.href} alt="" loading="lazy" width={54} height={54}
          referrerPolicy="no-referrer"
          ref={(image) => {
            if (image?.complete && image.naturalWidth > 0) image.dataset.loaded = "true";
          }}
          onLoad={(event) => { event.currentTarget.dataset.loaded = "true"; }} />
      )}
    </span>
  );
}
