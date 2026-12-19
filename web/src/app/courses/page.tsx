import type { Metadata } from "next";
import Link from "next/link";
import type { CourseSearchParams, Level } from "@lms/api-client";
import { serverApi, safe } from "@/lib/server-api";
import { CourseGrid } from "@/components/CourseCard";
import { EmptyState } from "@/components/ui";

export const dynamic = "force-dynamic";
export const metadata: Metadata = { title: "Browse courses" };

type SP = Record<string, string | undefined>;

function href(sp: SP, patch: SP) {
  const next = { ...sp, ...patch };
  const p = new URLSearchParams(Object.entries(next).filter(([, v]) => v) as [string, string][]);
  return `/courses?${p}`;
}

export default async function CoursesPage({ searchParams }: { searchParams: Promise<SP> }) {
  const sp = await searchParams;
  const page = Math.max(0, Number(sp.page ?? 0) || 0);
  const params: CourseSearchParams = {
    q: sp.q, category: sp.category, level: sp.level as Level | undefined, language: sp.language,
    free: sp.price === "free" ? true : sp.price === "paid" ? false : undefined, minRating: sp.rating ? Number(sp.rating) : undefined,
    subscription: sp.plus === "1" ? true : undefined, sort: (sp.sort as CourseSearchParams["sort"]) ?? undefined, page, size: 24,
  };
  const [result, categories] = await Promise.all([
    safe(serverApi.catalog.search(params), null),
    safe(serverApi.catalog.categories(), []),
  ]);
  const filterLink = (label: string, key: string, value?: string) => {
    const active = sp[key] === value;
    return (
      <Link key={key + value} href={href(sp, { [key]: active ? undefined : value, page: undefined })} aria-current={active ? "true" : undefined}
            className={`block rounded px-2 py-1 text-sm ${active ? "bg-brand-100 font-medium text-brand-700" : "hover:bg-slate-100"}`}>{label}</Link>
    );
  };
  return (
    <div className="mx-auto grid max-w-7xl gap-8 px-4 py-8 lg:grid-cols-[220px_1fr]">
      <aside aria-label="Filters" className="space-y-6">
        <div><h2 className="mb-2 text-sm font-semibold">Category</h2>{categories.map((c) => filterLink(c.name, "category", c.slug))}</div>
        <div><h2 className="mb-2 text-sm font-semibold">Level</h2>{[["Beginner", "BEGINNER"], ["Intermediate", "INTERMEDIATE"], ["Advanced", "ADVANCED"], ["All levels", "ALL_LEVELS"]].map(([l, v]) => filterLink(l, "level", v))}</div>
        <div><h2 className="mb-2 text-sm font-semibold">Price</h2>{filterLink("Free", "price", "free")}{filterLink("Paid", "price", "paid")}{filterLink("Included in Plus", "plus", "1")}</div>
        <div><h2 className="mb-2 text-sm font-semibold">Rating</h2>{["4", "3"].map((r) => filterLink(`${r}.0 & up`, "rating", r))}</div>
      </aside>
      <section>
        <div className="mb-6 flex flex-wrap items-center justify-between gap-3">
          <h1 className="text-2xl font-bold">{sp.q ? `Results for “${sp.q}”` : "All courses"}{result && <span className="ml-2 text-base font-normal text-slate-500">({result.totalItems.toLocaleString("en-IN")})</span>}</h1>
          <form className="flex items-center gap-2" action="/courses">
            {Object.entries(sp).filter(([k, v]) => k !== "sort" && k !== "page" && v).map(([k, v]) => <input key={k} type="hidden" name={k} value={v} />)}
            <label htmlFor="sort" className="text-sm text-slate-600">Sort by</label>
            <select id="sort" name="sort" defaultValue={sp.sort ?? ""} className="h-9 rounded-lg border border-slate-300 bg-white px-2 text-sm">
              <option value="">Most relevant</option><option value="popular">Most popular</option><option value="rating">Highest rated</option>
              <option value="newest">Newest</option><option value="price_asc">Price: low to high</option><option value="price_desc">Price: high to low</option>
            </select>
            <button className="h-9 rounded-lg border border-slate-300 bg-white px-3 text-sm">Apply</button>
          </form>
        </div>
        {!result ? <EmptyState title="Catalog temporarily unavailable" description="Please try again in a moment." />
          : result.items.length === 0 ? <EmptyState title="No courses match your filters" description="Try removing a filter or searching for something broader." />
          : <CourseGrid courses={result.items} />}
        {result && result.totalPages > 1 && (
          <nav className="mt-8 flex justify-center gap-3" aria-label="Pagination">
            {page > 0 && <Link className="rounded-lg border bg-white px-3 py-1.5 text-sm" href={href(sp, { page: String(page - 1) })}>Previous</Link>}
            <span className="px-2 py-1.5 text-sm text-slate-600">Page {page + 1} of {result.totalPages}</span>
            {page + 1 < result.totalPages && <Link className="rounded-lg border bg-white px-3 py-1.5 text-sm" href={href(sp, { page: String(page + 1) })}>Next</Link>}
          </nav>
        )}
      </section>
    </div>
  );
}
