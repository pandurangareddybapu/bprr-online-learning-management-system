"use client";

import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { formatDate } from "@lms/api-client";
import { useApi } from "@/lib/api";
import { toast } from "@/lib/toast";
import { Badge, Button, Card, EmptyState, Input, Spinner } from "@/components/ui";

export default function Moderation() {
  const api = useApi();
  const qc = useQueryClient();
  const list = useQuery({ queryKey: ["moderation"], queryFn: () => api.admin.moderation() });
  const [res, setRes] = useState<Record<string, string>>({});
  const resolve = useMutation({
    mutationFn: ({ id, status }: { id: string; status: "RESOLVED" | "DISMISSED" }) => api.admin.resolveCase(id, status, res[id] || status.toLowerCase()),
    onSuccess: () => qc.invalidateQueries({ queryKey: ["moderation"] }), onError: toast.error,
  });
  return (
    <div className="space-y-4">
      <h1 className="text-2xl font-bold">Moderation queue</h1>
      {list.isLoading ? <Spinner /> : !list.data?.items.length ? <EmptyState title="No open cases" /> : list.data.items.map((c) => (
        <Card key={c.id} className="space-y-2 p-4">
          <p><Badge>{c.resourceType}</Badge> <Badge tone="warning">{c.reason}</Badge> <span className="text-xs text-slate-500">{c.resourceId} · {formatDate(c.createdAt)}</span></p>
          {c.details && <p className="text-sm">{c.details}</p>}
          <div className="flex flex-wrap gap-2">
            <Input aria-label="Resolution" placeholder="Resolution notes" className="w-72" value={res[c.id] ?? ""} onChange={(e) => setRes({ ...res, [c.id]: e.target.value })} />
            <Button size="sm" onClick={() => resolve.mutate({ id: c.id, status: "RESOLVED" })}>Resolve</Button>
            <Button size="sm" variant="secondary" onClick={() => resolve.mutate({ id: c.id, status: "DISMISSED" })}>Dismiss</Button>
          </div>
        </Card>
      ))}
    </div>
  );
}
