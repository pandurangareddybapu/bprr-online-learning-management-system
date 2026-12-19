import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";
import { formatDate, formatDuration, LEVEL_LABEL } from "@lms/api-client";
import { serverApi, safe } from "@/lib/server-api";
import { Badge, Card } from "@/components/ui";
import { Rating } from "@/components/Rating";
import { CourseGrid } from "@/components/CourseCard";
import { CourseActions, PreviewButton, Reviews } from "./client";

export const dynamic = "force-dynamic";

export async function generateMetadata({ params }: { params: Promise<{ slug: string }> }): Promise<Metadata> {
  const c = await safe(serverApi.catalog.course((await params).slug), null);
  return c ? { title: c.title, description: c.subtitle ?? c.description?.slice(0, 160), openGraph: { images: c.thumbnailUrl ? [c.thumbnailUrl] : [] } } : {};
}

export default async function CoursePage({ params }: { params: Promise<{ slug: string }> }) {
  const { slug } = await params;
  const course = await safe(serverApi.catalog.course(slug), null);
  if (!course) notFound();
  const related = await safe(serverApi.catalog.related(slug), []);
  const jsonLd = {
    "@context": "https://schema.org", "@type": "Course", name: course.title, description: course.subtitle ?? course.description,
    provider: { "@type": "Person", name: course.instructor.displayName },
    offers: { "@type": "Offer", price: (course.priceMinor / 100).toFixed(2), priceCurrency: course.currency },
    ...(course.ratingCount > 0 ? { aggregateRating: { "@type": "AggregateRating", ratingValue: course.ratingAvg, ratingCount: course.ratingCount } } : {}),
  };
  return (
    <div>
      <script type="application/ld+json" dangerouslySetInnerHTML={{ __html: JSON.stringify(jsonLd).replace(/</g, "\\u003c") }} />
      <section className="bg-ink text-white">
        <div className="mx-auto grid max-w-7xl gap-8 px-4 py-10 lg:grid-cols-[1fr_360px]">
          <div>
            {course.category && <Link href={`/courses?category=${course.category.slug}`} className="text-sm text-brand-100 hover:underline">{course.category.name}</Link>}
            <h1 className="mt-2 text-3xl font-bold md:text-4xl">{course.title}</h1>
            {course.subtitle && <p className="mt-3 text-lg text-slate-200">{course.subtitle}</p>}
            <div className="mt-4 flex flex-wrap items-center gap-4 text-sm text-slate-200">
              <Rating value={course.ratingAvg} count={course.ratingCount} />
              <span>{course.enrollmentCount.toLocaleString("en-IN")} learners</span>
              <span>Created by <Link className="underline" href={`/instructors/${course.instructor.userId}`}>{course.instructor.displayName}</Link></span>
              <span>Updated {formatDate(course.updatedAt)}</span>
              <span>{course.language.toUpperCase()}</span>
            </div>
          </div>
          <Card className="self-start p-5 text-ink">
            <div className="mb-4 aspect-video overflow-hidden rounded-lg bg-slate-200">
              
              {course.thumbnailUrl && <img src={course.thumbnailUrl} alt="" className="h-full w-full object-cover" />}
            </div>
            <CourseActions course={course} />
            <ul className="mt-4 space-y-1 text-sm text-slate-600">
              <li>{formatDuration(course.durationSeconds)} on-demand video</li>
              <li>{course.lessonCount} lessons · {LEVEL_LABEL[course.level]}</li>
              <li>Certificate of completion</li>
              <li>Access on web, Android and iOS</li>
            </ul>
          </Card>
        </div>
      </section>
      <div className="mx-auto grid max-w-7xl gap-8 px-4 py-10 lg:grid-cols-[1fr_360px]">
        <div className="space-y-10">
          {course.outcomes.length > 0 && (
            <Card className="p-6">
              <h2 className="mb-3 text-xl font-bold">What you&apos;ll learn</h2>
              <ul className="grid gap-2 text-sm md:grid-cols-2">{course.outcomes.map((o) => <li key={o} className="flex gap-2"><span aria-hidden>✓</span>{o}</li>)}</ul>
            </Card>
          )}
          <section aria-labelledby="curriculum">
            <h2 id="curriculum" className="mb-3 text-xl font-bold">Course content</h2>
            <div className="divide-y divide-slate-200 overflow-hidden rounded-xl border border-slate-200 bg-white">
              {course.sections.map((s) => (
                <details key={s.id} open className="group">
                  <summary className="flex cursor-pointer items-center justify-between bg-slate-50 px-4 py-3 font-medium">
                    {s.title}<span className="text-xs text-slate-500">{s.lessons.length} lessons · {formatDuration(s.lessons.reduce((a, l) => a + l.durationSeconds, 0))}</span>
                  </summary>
                  <ul>
                    {s.lessons.map((l) => (
                      <li key={l.id} className="flex items-center justify-between px-4 py-2 text-sm">
                        <span className="flex items-center gap-2"><Badge>{l.type.toLowerCase()}</Badge>{l.title}</span>
                        <span className="flex items-center gap-3 text-slate-500">
                          {l.preview && l.type === "VIDEO" && <PreviewButton courseId={course.id} lessonId={l.id} title={l.title} />}
                          {formatDuration(l.durationSeconds)}
                        </span>
                      </li>
                    ))}
                  </ul>
                </details>
              ))}
            </div>
          </section>
          {course.requirements.length > 0 && (
            <section><h2 className="mb-3 text-xl font-bold">Requirements</h2><ul className="list-disc space-y-1 pl-6 text-sm">{course.requirements.map((r) => <li key={r}>{r}</li>)}</ul></section>
          )}
          {course.description && (
            <section><h2 className="mb-3 text-xl font-bold">Description</h2><div className="whitespace-pre-line text-sm leading-7 text-slate-700">{course.description}</div></section>
          )}
          <section>
            <h2 className="mb-3 text-xl font-bold">Instructor</h2>
            <Link href={`/instructors/${course.instructor.userId}`} className="font-semibold text-brand-700 underline">{course.instructor.displayName}</Link>
            {course.instructor.headline && <p className="text-sm text-slate-600">{course.instructor.headline}</p>}
          </section>
          <Reviews courseId={course.id} />
        </div>
      </div>
      {related.length > 0 && (
        <section className="mx-auto max-w-7xl px-4 pb-10"><h2 className="mb-4 text-xl font-bold">Learners also viewed</h2><CourseGrid courses={related} /></section>
      )}
    </div>
  );
}
