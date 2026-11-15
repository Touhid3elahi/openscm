import type { NextConfig } from "next";

const backend = process.env.BACKEND_URL ?? "http://localhost:8081";

const nextConfig: NextConfig = {
  // Browser calls /api/* on the same origin; Next.js forwards them to Spring Boot (no CORS needed).
  async rewrites() {
    return [{ source: "/api/:path*", destination: `${backend}/api/:path*` }];
  },
};

export default nextConfig;
