"use client";

import Link from "next/link";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { formatDate } from "@lms/api-client";
import { useApi } from "@/lib/api";
import { RequireAuth } from "@/components/RequireAuth";
import { Button, EmptyState, Spinner } from "@/components/ui";

function List() {
  const api = useApi();
  const qc = useQueryClient();
  const q = useQuery({ queryKey: ["notifications"], queryFn: () => api.me.notifications() });
  const refresh = () => { qc.invalidateQueries({ queryKey: ["notifications"] }); qc.invalidateQueries({ queryKey: ["unread"] }); };
  const readAll = useMutation({ mutationFn: () => api.me.markAllRead(), onSuccess: refresh });
  const read = useMutation({ mutationFn: (id: string) => api.me.markRead(id), onSuccess: refresh });
  if (q.isLoading) return <Spinner />;
  if (!q.data?.items.length) return <EmptyState title="You're all caught up" />;
  return (
    <>
      <div className="mb-3 flex justify-end"><Button variant="secondary" size="sm" onClick={() => readAll.mutate()}>Mark all as read</Button></div>
      <ul className="divide-y divide-slate-200 rounded-xl border border-slate-200 bg-white">
        {q.data.items.map((n) => (
          <li key={n.id} className={`p-4 ${n.read ? "" : "bg-brand-50"}`}>
            <div className="flex justify-between gap-4">
              <div>
                <p className="font-medium">{n.link ? <Link href={n.link} onClick={() => !n.read && read.mutate(n.id)} className="hover:underline">{n.title}</Link> : n.title}</p>
                <p className="whitespace-pre-line text-sm text-slate-600">{n.body}</p>
              </div>
              <span className="shrink-0 text-xs text-slate-500">{formatDate(n.createdAt)}</span>
            </div>
          </li>
        ))}
      </ul>
    </>
  );
}

export default function NotificationsPage() {
  return <RequireAuth><div className="mx-auto max-w-3xl px-4 py-8"><h1 className="mb-6 text-2xl font-bold">Notifications</h1><List /></div></RequireAuth>;
}
