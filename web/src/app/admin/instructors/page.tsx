"use client";

import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useApi } from "@/lib/api";
import { toast } from "@/lib/toast";
import { Button, Card, EmptyState, Input, Select, Spinner } from "@/components/ui";

export default function AdminInstructors() {
  const api = useApi();
  const qc = useQueryClient();
  const [status, setStatus] = useState("PENDING");
  const list = useQuery({ queryKey: ["admin-instructors", status], queryFn: () => api.admin.instructors(status) });
  const [reasons, setReasons] = useState<Record<string, string>>({});
  const refresh = () => qc.invalidateQueries({ queryKey: ["admin-instructors"] });
  const approve = useMutation({ mutationFn: (id: string) => api.admin.approveInstructor(id), onSuccess: refresh, onError: toast.error });
  const reject = useMutation({ mutationFn: (id: string) => api.admin.rejectInstructor(id, reasons[id]), onSuccess: refresh, onError: toast.error });
  return (
    <div className="space-y-4">
      <div className="flex items-center justify-between"><h1 className="text-2xl font-bold">Instructor applications</h1>
        <Select aria-label="Status" className="w-40" value={status} onChange={(e) => setStatus(e.target.value)}>{["PENDING", "APPROVED", "REJECTED", "SUSPENDED"].map((s) => <option key={s}>{s}</option>)}</Select></div>
      {list.isLoading ? <Spinner /> : !list.data?.items.length ? <EmptyState title="Nothing here" /> : list.data.items.map((p) => (
        <Card key={p.userId} className="space-y-2 p-5">
          <p className="font-semibold">{p.displayName} <span className="text-sm font-normal text-slate-500">· {p.headline}</span></p>
          <p className="whitespace-pre-line text-sm text-slate-700">{p.bio}</p>
          <p className="text-xs text-slate-500">Expertise: {p.expertise.join(", ")}{p.websiteUrl && <> · <a className="underline" href={p.websiteUrl} rel="noopener noreferrer nofollow" target="_blank">{p.websiteUrl}</a></>}</p>
          {status === "PENDING" && (
            <div className="flex flex-wrap gap-2 pt-2">
              <Button size="sm" loading={approve.isPending && approve.variables === p.userId} onClick={() => approve.mutate(p.userId)}>Approve</Button>
              <Input aria-label="Rejection reason" placeholder="Reason for rejection" className="w-72" value={reasons[p.userId] ?? ""} onChange={(e) => setReasons({ ...reasons, [p.userId]: e.target.value })} />
              <Button size="sm" variant="secondary" disabled={!reasons[p.userId]} onClick={() => reject.mutate(p.userId)}>Reject</Button>
            </div>
          )}
        </Card>
      ))}
    </div>
  );
}
