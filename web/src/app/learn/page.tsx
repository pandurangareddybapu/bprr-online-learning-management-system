"use client";

import Link from "next/link";
import { useQuery } from "@tanstack/react-query";
import { formatDuration } from "@lms/api-client";
import { useApi } from "@/lib/api";
import { RequireAuth } from "@/components/RequireAuth";
import { Card, EmptyState, ErrorState, Progress, Spinner, Badge, buttonVariants } from "@/components/ui";

function Dashboard() {
  const api = useApi();
  const q = useQuery({ queryKey: ["my-courses"], queryFn: () => api.me.enrollments() });
  if (q.isLoading) return <Spinner />;
  if (q.error) return <ErrorState error={q.error} retry={() => q.refetch()} />;
  const items = q.data?.items ?? [];
  if (!items.length) return <EmptyState title="Start your first course" description="Courses you enroll in or buy will appear here." action={<Link href="/courses" className={buttonVariants()}>Browse courses</Link>} />;
  const inProgress = items.find((i) => i.enrollment.status === "ACTIVE" && i.enrollment.progressPercent > 0);
  return (
    <div className="space-y-8">
      {inProgress && (
        <Card className="flex flex-col gap-4 p-5 md:flex-row md:items-center">
          <div className="flex-1">
            <p className="text-xs font-medium uppercase text-slate-500">Continue learning</p>
            <p className="text-lg font-semibold">{inProgress.title}</p>
            <div className="mt-2 max-w-md"><Progress value={inProgress.enrollment.progressPercent} /></div>
          </div>
          <Link href={`/learn/${inProgress.enrollment.courseId}`} className={buttonVariants()}>Resume</Link>
        </Card>
      )}
      <div className="grid gap-5 sm:grid-cols-2 lg:grid-cols-3">
        {items.map((c) => (
          <Card key={c.enrollment.id} className="overflow-hidden">
            <div className="aspect-video bg-slate-200">{c.thumbnailUrl && <img src={c.thumbnailUrl} alt="" className="h-full w-full object-cover" />}</div>
            <div className="space-y-2 p-4">
              <p className="font-semibold">{c.title}</p>
              <div className="flex gap-2">
                {c.enrollment.status === "COMPLETED" && <Badge tone="success">Completed</Badge>}
                {!c.accessible && <Badge tone="warning">Access paused</Badge>}
                <Badge>{formatDuration(c.durationSeconds)}</Badge>
              </div>
              <Progress value={c.enrollment.progressPercent} label={`${c.title} progress`} />
              <p className="text-xs text-slate-500">{c.enrollment.progressPercent}% complete</p>
              <Link href={`/learn/${c.enrollment.courseId}`} className={buttonVariants({ size: "sm", variant: "secondary", className: "w-full" })}>
                {c.enrollment.progressPercent === 0 ? "Start course" : "Continue"}
              </Link>
            </div>
          </Card>
        ))}
      </div>
    </div>
  );
}

export default function LearnPage() {
  return <RequireAuth><div className="mx-auto max-w-7xl px-4 py-8"><h1 className="mb-6 text-2xl font-bold">My learning</h1><Dashboard /></div></RequireAuth>;
}
