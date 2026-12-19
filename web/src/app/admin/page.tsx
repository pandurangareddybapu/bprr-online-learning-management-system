"use client";

import { useQuery } from "@tanstack/react-query";
import { formatMoney } from "@lms/api-client";
import { useApi } from "@/lib/api";
import { Card, Spinner, Stat } from "@/components/ui";

export default function AdminOverview() {
  const api = useApi();
  const o = useQuery({ queryKey: ["admin-overview"], queryFn: () => api.admin.overview(), refetchInterval: 60_000 });
  const daily = useQuery({ queryKey: ["admin-daily"], queryFn: () => api.admin.daily(30) });
  if (o.isLoading) return <Spinner />;
  const d = o.data!;
  const max = Math.max(1, ...(daily.data ?? []).map((x) => x.grossMinor));
  return (
    <div className="space-y-6">
      <h1 className="text-2xl font-bold">Platform overview</h1>
      <div className="grid gap-4 md:grid-cols-4">
        <Stat label="Gross sales (30d)" value={formatMoney(d.grossSalesMinor30d)} hint={`Net ${formatMoney(d.netRevenueMinor30d)}`} />
        <Stat label="Platform fees (30d)" value={formatMoney(d.platformFeesMinor30d)} hint={`Refunds ${formatMoney(d.refundsMinor30d)}`} />
        <Stat label="MRR" value={formatMoney(d.mrrMinor)} hint={`${d.activeSubscriptions} active subscriptions`} />
        <Stat label="Completion rate" value={`${d.completionRatePercent}%`} hint={`${d.completions} completions`} />
        <Stat label="Users" value={d.users.toLocaleString("en-IN")} hint={`${d.activeUsers30d} active in 30d`} />
        <Stat label="Enrollments" value={d.enrollments.toLocaleString("en-IN")} hint={`${d.enrollments30d} in 30d`} />
        <Stat label="Courses" value={d.publishedCourses} hint={`${d.coursesInReview} awaiting review`} />
        <Stat label="Instructors" value={d.approvedInstructors} hint={`${d.pendingInstructors} pending applications`} />
        <Stat label="Watch minutes (30d)" value={d.watchMinutes30d.toLocaleString("en-IN")} />
        <Stat label="Refunds to review" value={d.pendingRefunds} />
        <Stat label="Failed media jobs" value={d.failedMediaJobs} />
      </div>
      <Card className="p-6">
        <h2 className="mb-4 font-semibold">Daily gross sales (30 days)</h2>
        <div className="flex h-40 items-end gap-1" role="img" aria-label="Bar chart of daily gross sales for the last 30 days">
          {daily.data?.map((x) => (
            <div key={x.day} title={`${x.day}: ${formatMoney(x.grossMinor)} · ${x.orders} orders · ${x.enrollments} enrollments`}
                 className="flex-1 rounded-t bg-brand-500" style={{ height: `${Math.max(2, (x.grossMinor / max) * 100)}%` }} />
          ))}
        </div>
      </Card>
    </div>
  );
}
