import type { NextConfig } from "next";

const nextConfig: NextConfig = {
  // 容器使用独立的服务端产物，运行镜像无需安装开发依赖。
  output: "standalone",
  poweredByHeader: false,
  devIndicators: false,
};

export default nextConfig;
