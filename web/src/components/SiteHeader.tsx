"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { Bell, GraduationCap, Search, ShoppingCart } from "lucide-react";
import { useAuth } from "@/lib/auth";
import { useApi, useMe } from "@/lib/api";
import { config } from "@/lib/config";
import { Button } from "./ui";

export function SiteHeader() {
  const { user, login, register, logout } = useAuth();
  const { me, isInstructor, isAdmin } = useMe();
  const api = useApi();
  const router = useRouter();
  const [q, setQ] = useState("");
  const [menu, setMenu] = useState(false);
  const unread = useQuery({ queryKey: ["unread"], queryFn: () => api.me.unread(), enabled: !!user, refetchInterval: 60_000 });
  const cart = useQuery({ queryKey: ["cart"], queryFn: () => api.commerce.cart(), enabled: !!user });
  const cartCount = (cart.data?.courseIds.length ?? 0) + (cart.data?.bundleIds.length ?? 0);

  return (
    <header className="sticky top-0 z-40 border-b border-slate-200 bg-white/95 backdrop-blur">
      <a href="#main" className="sr-only focus:not-sr-only focus:absolute focus:left-2 focus:top-2 focus:rounded focus:bg-white focus:p-2">Skip to content</a>
      <div className="mx-auto flex h-16 max-w-7xl items-center gap-4 px-4">
        <Link href="/" className="flex items-center gap-2 font-bold text-brand-700"><GraduationCap aria-hidden /> {config.siteName}</Link>
        <Link href="/courses" className="hidden text-sm text-slate-700 hover:text-ink md:block">Explore</Link>
        <form role="search" className="relative hidden flex-1 md:block" onSubmit={(e) => { e.preventDefault(); router.push(`/courses?q=${encodeURIComponent(q)}`); }}>
          <Search className="absolute left-3 top-2.5 h-5 w-5 text-slate-400" aria-hidden />
          <input aria-label="Search courses" value={q} onChange={(e) => setQ(e.target.value)} placeholder="Search for anything"
                 className="h-10 w-full rounded-full border border-slate-300 bg-slate-50 pl-10 pr-4 text-sm" />
        </form>
        <nav className="ml-auto flex items-center gap-2" aria-label="Account">
          <Link href="/plans" className="hidden text-sm text-slate-700 hover:text-ink lg:block">Plus</Link>
          {!isInstructor && <Link href="/teach" className="hidden text-sm text-slate-700 hover:text-ink lg:block">Teach</Link>}
          {user ? (
            <>
              <Link href="/learn" className="text-sm font-medium text-slate-700 hover:text-ink">My learning</Link>
              {isInstructor && <Link href="/studio" className="text-sm font-medium text-slate-700 hover:text-ink">Studio</Link>}
              {isAdmin && <Link href="/admin" className="text-sm font-medium text-slate-700 hover:text-ink">Admin</Link>}
              <Link href="/cart" className="relative rounded-full p-2 hover:bg-slate-100" aria-label={`Cart, ${cartCount} items`}>
                <ShoppingCart className="h-5 w-5" aria-hidden />
                {cartCount > 0 && <span className="absolute -right-0.5 -top-0.5 rounded-full bg-brand-600 px-1.5 text-[10px] font-bold text-white">{cartCount}</span>}
              </Link>
              <Link href="/notifications" className="relative rounded-full p-2 hover:bg-slate-100" aria-label={`Notifications, ${unread.data?.unread ?? 0} unread`}>
                <Bell className="h-5 w-5" aria-hidden />
                {(unread.data?.unread ?? 0) > 0 && <span className="absolute right-1 top-1 h-2 w-2 rounded-full bg-red-500" />}
              </Link>
              <div className="relative">
                <button onClick={() => setMenu(!menu)} aria-expanded={menu} aria-haspopup="menu"
                        className="flex h-9 w-9 items-center justify-center rounded-full bg-brand-600 text-sm font-semibold text-white">
                  {(me?.displayName ?? "?").slice(0, 1).toUpperCase()}
                </button>
                {menu && (
                  <div role="menu" className="absolute right-0 mt-2 w-56 rounded-lg border border-slate-200 bg-white py-1 shadow-lg" onClick={() => setMenu(false)}>
                    <p className="truncate px-4 py-2 text-xs text-slate-500">{me?.email}</p>
                    {[["/account", "Account settings"], ["/account/orders", "Purchase history"], ["/account/subscription", "Subscription"],
                      ["/certificates", "Certificates"]].map(([href, label]) => (
                      <Link key={href} role="menuitem" href={href} className="block px-4 py-2 text-sm hover:bg-slate-50">{label}</Link>
                    ))}
                    <button role="menuitem" onClick={() => logout()} className="block w-full px-4 py-2 text-left text-sm hover:bg-slate-50">Sign out</button>
                  </div>
                )}
              </div>
            </>
          ) : (
            <>
              <Button variant="secondary" size="sm" onClick={() => login()}>Log in</Button>
              <Button size="sm" onClick={() => register()}>Sign up</Button>
            </>
          )}
        </nav>
      </div>
    </header>
  );
}

export function SiteFooter() {
  return (
    <footer className="mt-16 border-t border-slate-200 bg-white">
      <div className="mx-auto grid max-w-7xl gap-6 px-4 py-10 text-sm text-slate-600 md:grid-cols-4">
        <div><p className="font-semibold text-ink">{config.siteName}</p><p className="mt-2">Learn from independent experts. Teach what you know.</p></div>
        <div className="space-y-1"><p className="font-semibold text-ink">Learn</p><Link href="/courses" className="block">Browse courses</Link><Link href="/plans" className="block">Plus subscription</Link><Link href="/paths" className="block">Learning paths</Link></div>
        <div className="space-y-1"><p className="font-semibold text-ink">Teach</p><Link href="/teach" className="block">Become an instructor</Link><Link href="/studio" className="block">Instructor studio</Link></div>
        <div className="space-y-1"><p className="font-semibold text-ink">Company</p><Link href="/legal/privacy" className="block">Privacy</Link><Link href="/legal/terms" className="block">Terms &amp; refunds</Link><Link href="/certificates/verify" className="block">Verify a certificate</Link></div>
      </div>
    </footer>
  );
}
