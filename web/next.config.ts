import type { NextConfig } from "next";

const api = process.env.NEXT_PUBLIC_API_URL ?? "http://localhost:8080";
const issuer = process.env.NEXT_PUBLIC_OIDC_ISSUER ?? "http://localhost:8180/realms/lms";
const storage = process.env.NEXT_PUBLIC_STORAGE_ORIGIN ?? "http://localhost:8333";
const origin = (u: string) => new URL(u).origin;

// Strict CSP: only our API, identity provider, object storage (direct uploads, images) and the payment provider.
const csp = [
  "default-src 'self'",
  `script-src 'self' 'unsafe-inline' https://checkout.razorpay.com${process.env.NODE_ENV === "development" ? " 'unsafe-eval'" : ""}`,
  "style-src 'self' 'unsafe-inline'",
  `img-src 'self' data: blob: ${origin(api)} ${origin(storage)}`,
  `media-src 'self' blob: ${origin(api)}`,
  `connect-src 'self' ${origin(api)} ${origin(issuer)} ${origin(storage)} https://api.razorpay.com https://lumberjack.razorpay.com`,
  `frame-src https://api.razorpay.com https://checkout.razorpay.com ${origin(issuer)}`,
  "font-src 'self' data:",
  "object-src 'none'",
  "base-uri 'self'",
  "form-action 'self'",
  "frame-ancestors 'none'",
].join("; ");

const nextConfig: NextConfig = {
  output: "standalone",
  reactStrictMode: true,
  poweredByHeader: false,
  transpilePackages: ["@lms/api-client"],
  images: { unoptimized: true },
  async headers() {
    return [{
      source: "/:path*",
      headers: [
        { key: "Content-Security-Policy", value: csp },
        { key: "X-Content-Type-Options", value: "nosniff" },
        { key: "Referrer-Policy", value: "strict-origin-when-cross-origin" },
        { key: "Permissions-Policy", value: "camera=(), microphone=(), geolocation=(), payment=(self \"https://checkout.razorpay.com\")" },
        { key: "Strict-Transport-Security", value: "max-age=31536000; includeSubDomains" },
      ],
    }];
  },
};

export default nextConfig;
