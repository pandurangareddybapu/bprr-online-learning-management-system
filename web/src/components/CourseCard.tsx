import Link from "next/link";
import { formatDuration, formatMoney, LEVEL_LABEL, type CourseCard as Course } from "@lms/api-client";
import { Badge } from "./ui";
import { Rating } from "./Rating";

export function CourseCard({ course }: { course: Course }) {
  return (
    <Link href={`/courses/${course.slug}`} className="group flex flex-col overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm transition hover:shadow-md">
      <div className="aspect-video w-full bg-gradient-to-br from-brand-100 to-brand-50">
        {course.thumbnailUrl && (

          <img src={course.thumbnailUrl} alt="" loading="lazy" className="h-full w-full object-cover" />
        )}
      </div>
      <div className="flex flex-1 flex-col gap-1 p-4">
        <h3 className="line-clamp-2 font-semibold group-hover:text-brand-700">{course.title}</h3>
        <p className="text-xs text-slate-600">{course.instructorName}</p>
        <Rating value={course.ratingAvg} count={course.ratingCount} />
        <div className="mt-1 flex flex-wrap gap-1">
          <Badge>{LEVEL_LABEL[course.level]}</Badge>
          <Badge>{formatDuration(course.durationSeconds)}</Badge>
          {course.subscriptionEligible && <Badge tone="brand">In Plus</Badge>}
        </div>
        <p className="mt-auto pt-2 text-lg font-bold">{formatMoney(course.priceMinor, course.currency)}</p>
      </div>
    </Link>
  );
}

export function CourseGrid({ courses }: { courses: Course[] }) {
  return (
    <div className="grid gap-5 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4">
      {courses.map((c) => <CourseCard key={c.id} course={c} />)}
    </div>
  );
}
