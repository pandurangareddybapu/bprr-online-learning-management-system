"use client";

import { useQuery } from "@tanstack/react-query";
import { formatMoney } from "@lms/api-client";
import { useApi } from "@/lib/api";
import { Card, Spinner, Stat } from "@/components/ui";

export default function StudioAnalytics() {
  const api = useApi();
  const q = useQuery({ queryKey: ["studio-analytics"], queryFn: () => api.studio.analytics() });
  if (q.isLoading) return <Spinner />;
  const a = q.data!;
  return (
    <div className="space-y-6">
      <h1 className="text-2xl font-bold">Analytics</h1>
      <div className="grid gap-4 md:grid-cols-4">
        <Stat label="Learners" value={a.learners.toLocaleString("en-IN")} />
        <Stat label="Earnings (30 days)" value={formatMoney(a.revenueMinor30d)} />
        <Stat label="Minutes watched (30 days)" value={a.watchMinutes30d.toLocaleString("en-IN")} />
        <Stat label="Average rating" value={a.avgRating ? a.avgRating.toFixed(2) : "-"} hint={`${a.publishedCourses}/${a.courses} courses published`} />
      </div>
      <Card className="overflow-x-auto">
        <table className="w-full text-sm">
          <caption className="sr-only">Course performance</caption>
          <thead className="bg-slate-50 text-left"><tr><th className="p-3">Course</th><th className="p-3 text-right">Learners</th><th className="p-3 text-right">Completions</th><th className="p-3 text-right">Rating</th><th className="p-3 text-right">Minutes (30d)</th><th className="p-3 text-right">Earnings</th></tr></thead>
          <tbody>{a.topCourses.map((c) => (
            <tr key={c.courseId} className="border-t border-slate-100"><td className="p-3">{c.title}</td><td className="p-3 text-right">{c.enrollments}</td><td className="p-3 text-right">{c.completions}</td>
              <td className="p-3 text-right">{c.rating ? c.rating.toFixed(1) : "-"} ({c.ratingCount})</td><td className="p-3 text-right">{c.watchMinutes30d}</td><td className="p-3 text-right">{formatMoney(c.revenueMinor)}</td></tr>
          ))}</tbody>
        </table>
      </Card>
    </div>
  );
}
