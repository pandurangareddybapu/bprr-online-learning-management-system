"use client";

import Link from "next/link";
import { useQuery } from "@tanstack/react-query";
import { formatDate } from "@lms/api-client";
import { useApi } from "@/lib/api";
import { RequireAuth } from "@/components/RequireAuth";
import { Card, EmptyState, Spinner } from "@/components/ui";

function List() {
  const api = useApi();
  const q = useQuery({ queryKey: ["certificates"], queryFn: () => api.me.certificates() });
  if (q.isLoading) return <Spinner />;
  if (!q.data?.length) return <EmptyState title="No certificates yet" description="Complete a course to earn your first certificate." />;
  return <div className="grid gap-4 md:grid-cols-2">{q.data.map((c) => (
    <Card key={c.id} className="p-5"><p className="font-semibold">{c.courseTitle}</p><p className="text-sm text-slate-600">Issued {formatDate(c.issuedAt)} · {c.serial}</p>
      <Link href={`/certificates/${c.serial}`} className="mt-2 inline-block text-sm text-brand-700 underline">View &amp; share</Link></Card>
  ))}</div>;
}

export default function CertificatesPage() {
  return <RequireAuth><div className="mx-auto max-w-5xl px-4 py-8"><h1 className="mb-6 text-2xl font-bold">My certificates</h1><List /></div></RequireAuth>;
}
