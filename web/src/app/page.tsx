import Link from "next/link";
import { serverApi, safe } from "@/lib/server-api";
import { CourseGrid } from "@/components/CourseCard";
import { buttonVariants } from "@/components/ui";

export const dynamic = "force-dynamic";

export default async function Home() {
  const empty = { items: [], page: 0, size: 0, totalItems: 0, totalPages: 0 };
  const [popular, newest, categories] = await Promise.all([
    safe(serverApi.catalog.search({ sort: "popular", size: 8 }), empty),
    safe(serverApi.catalog.search({ sort: "newest", size: 8 }), empty),
    safe(serverApi.catalog.categories(), []),
  ]);
  return (
    <>
      <section className="bg-gradient-to-br from-brand-700 to-brand-500 text-white">
        <div className="mx-auto max-w-7xl px-4 py-20">
          <h1 className="max-w-2xl text-4xl font-bold leading-tight md:text-5xl">Learn practical skills from people who do the work.</h1>
          <p className="mt-4 max-w-xl text-lg text-brand-100">Thousands of on-demand video courses from independent instructors. Learn at your pace, earn certificates, and keep lifetime access.</p>
          <div className="mt-8 flex flex-wrap gap-3">
            <Link href="/courses" className={buttonVariants({ size: "lg", className: "bg-white text-brand-700 hover:bg-brand-50" })}>Explore courses</Link>
            <Link href="/plans" className={buttonVariants({ size: "lg", variant: "secondary", className: "bg-transparent text-white border-white hover:bg-white/10" })}>Try Plus</Link>
          </div>
        </div>
      </section>
      <div className="mx-auto max-w-7xl space-y-12 px-4 py-12">
        {categories.length > 0 && (
          <section aria-labelledby="cats">
            <h2 id="cats" className="mb-4 text-2xl font-bold">Top categories</h2>
            <div className="flex flex-wrap gap-2">
              {categories.map((c) => (
                <Link key={c.id} href={`/courses?category=${c.slug}`} className="rounded-full border border-slate-300 bg-white px-4 py-2 text-sm hover:border-brand-500">{c.name}</Link>
              ))}
            </div>
          </section>
        )}
        <section aria-labelledby="popular">
          <h2 id="popular" className="mb-4 text-2xl font-bold">Most popular</h2>
          {popular.items.length ? <CourseGrid courses={popular.items} /> : <p className="text-slate-600">Courses will appear here once instructors publish them.</p>}
        </section>
        {newest.items.length > 0 && (
          <section aria-labelledby="new">
            <h2 id="new" className="mb-4 text-2xl font-bold">New and noteworthy</h2>
            <CourseGrid courses={newest.items} />
          </section>
        )}
        <section className="grid gap-6 rounded-2xl bg-white p-8 shadow-sm md:grid-cols-2">
          <div>
            <h2 className="text-2xl font-bold">Teach on {"Vidyalaya"}</h2>
            <p className="mt-2 text-slate-600">Create a course, upload your videos and reach learners across India. Earn on every sale and from Plus subscription minutes.</p>
          </div>
          <div className="flex items-center md:justify-end"><Link href="/teach" className={buttonVariants({ size: "lg" })}>Start teaching</Link></div>
        </section>
      </div>
    </>
  );
}
