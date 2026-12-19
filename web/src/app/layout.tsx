import type { Metadata, Viewport } from "next";
import "./globals.css";
import { Providers } from "./providers";
import { SiteFooter, SiteHeader } from "@/components/SiteHeader";
import { config } from "@/lib/config";

export const metadata: Metadata = {
  title: { default: `${config.siteName} - Learn from independent experts`, template: `%s | ${config.siteName}` },
  description: "On-demand video courses from independent instructors. Buy individual courses or subscribe to Plus.",
};

export const viewport: Viewport = { width: "device-width", initialScale: 1, themeColor: "#2453e0" };

export default function RootLayout({ children }: { children: React.ReactNode }) {
  return (
    <html lang="en">
      <body className="flex min-h-screen flex-col">
        <Providers>
          <SiteHeader />
          <main id="main" className="flex-1">{children}</main>
          <SiteFooter />
        </Providers>
      </body>
    </html>
  );
}
