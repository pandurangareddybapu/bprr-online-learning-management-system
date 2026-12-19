import { notFound } from "next/navigation";
import { serverApi, safe } from "@/lib/server-api";
import { CourseGrid } from "@/components/CourseCard";

export const dynamic = "force-dynamic";

export default async function InstructorPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  const [profile, courses] = await Promise.all([safe(serverApi.catalog.instructor(id), null), safe(serverApi.catalog.instructorCourses(id), null)]);
  if (!profile) notFound();
  return (
    <div className="mx-auto max-w-7xl px-4 py-10">
      <p className="text-sm uppercase tracking-wide text-slate-500">Instructor</p>
      <h1 className="text-3xl font-bold">{profile.displayName}</h1>
      {profile.headline && <p className="mt-1 text-lg text-slate-700">{profile.headline}</p>}
      {profile.expertise.length > 0 && <p className="mt-2 text-sm text-slate-600">Expertise: {profile.expertise.join(", ")}</p>}
      {profile.bio && <p className="mt-6 max-w-3xl whitespace-pre-line text-slate-700">{profile.bio}</p>}
      <h2 className="mb-4 mt-10 text-xl font-bold">Courses ({courses?.totalItems ?? 0})</h2>
      {courses && <CourseGrid courses={courses.items} />}
    </div>
  );
}
