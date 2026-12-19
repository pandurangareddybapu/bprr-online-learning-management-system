"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";

export function SectionNav({ items, title }: { items: [string, string][]; title: string }) {
  const path = usePathname();
  return (
    <nav aria-label={title} className="space-y-1">
      <p className="mb-2 px-3 text-xs font-semibold uppercase tracking-wide text-slate-500">{title}</p>
      {items.map(([href, label]) => {
        const active = href === path || (href !== items[0][0] && path.startsWith(href));
        return <Link key={href} href={href} aria-current={active ? "page" : undefined}
                     className={`block rounded-lg px-3 py-2 text-sm ${active ? "bg-brand-100 font-medium text-brand-700" : "hover:bg-slate-100"}`}>{label}</Link>;
      })}
    </nav>
  );
}
