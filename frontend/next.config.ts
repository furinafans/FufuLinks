import type { NextConfig } from "next";
import { fufulinksDocsUrl } from "./src/lib/documentation";

const nextConfig: NextConfig = {
  // 容器使用独立的服务端产物，运行镜像无需安装开发依赖。
  output: "standalone",
  poweredByHeader: false,
  devIndicators: false,
  async redirects() {
    // 兼容收藏夹和站外链接中原有的文档地址。
    return [{ source: "/docs", destination: fufulinksDocsUrl, permanent: true }];
  },
};

export default nextConfig;
