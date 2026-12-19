"use client";

import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { formatDate, formatMoney } from "@lms/api-client";
import { useApi } from "@/lib/api";
import { toast } from "@/lib/toast";
import { Button, Card, EmptyState, Input, Select, Spinner } from "@/components/ui";

export default function AdminRefunds() {
  const api = useApi();
  const qc = useQueryClient();
  const [status, setStatus] = useState("REQUESTED");
  const list = useQuery({ queryKey: ["admin-refunds", status], queryFn: () => api.admin.refunds(status) });
  const [notes, setNotes] = useState<Record<string, string>>({});
  const decide = useMutation({
    mutationFn: ({ id, approve }: { id: string; approve: boolean }) => api.admin.decideRefund(id, approve, notes[id] || (approve ? "Approved" : "Outside policy")),
    onSuccess: () => qc.invalidateQueries({ queryKey: ["admin-refunds"] }), onError: toast.error,
  });
  return (
    <div className="space-y-4">
      <div className="flex items-center justify-between"><h1 className="text-2xl font-bold">Refund requests</h1>
        <Select aria-label="Status" className="w-40" value={status} onChange={(e) => setStatus(e.target.value)}>{["REQUESTED", "PROCESSING", "PROCESSED", "REJECTED", "FAILED"].map((s) => <option key={s}>{s}</option>)}</Select></div>
      {list.isLoading ? <Spinner /> : !list.data?.items.length ? <EmptyState title="No refunds in this state" /> : list.data.items.map((r) => (
        <Card key={r.id} className="space-y-2 p-4">
          <p className="font-medium">{formatMoney(r.amountMinor)} · {r.itemIds.length} item(s) · requested {formatDate(r.createdAt)}</p>
          <p className="text-sm text-slate-700">“{r.reason}”</p>
          {status === "REQUESTED" && (
            <div className="flex flex-wrap gap-2">
              <Input aria-label="Decision note" placeholder="Note to learner" className="w-72" value={notes[r.id] ?? ""} onChange={(e) => setNotes({ ...notes, [r.id]: e.target.value })} />
              <Button size="sm" onClick={() => decide.mutate({ id: r.id, approve: true })}>Approve</Button>
              <Button size="sm" variant="secondary" onClick={() => decide.mutate({ id: r.id, approve: false })}>Reject</Button>
            </div>
          )}
        </Card>
      ))}
    </div>
  );
}
