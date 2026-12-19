"use client";

import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { formatDate, formatDuration, formatMoney, type StudioCourse } from "@lms/api-client";
import { useApi } from "@/lib/api";
import { toast } from "@/lib/toast";
import { VideoPlayer } from "@/components/VideoPlayer";
import { Badge, Button, Card, EmptyState, Modal, Select, Spinner, Textarea } from "@/components/ui";

export default function AdminCourses() {
  const api = useApi();
  const qc = useQueryClient();
  const [status, setStatus] = useState("IN_REVIEW");
  const list = useQuery({ queryKey: ["admin-courses", status], queryFn: () => api.admin.courses(status) });
  const [open, setOpen] = useState<StudioCourse | null>(null);
  const [reason, setReason] = useState("");
  const [preview, setPreview] = useState<any>(null);
  const refresh = () => { qc.invalidateQueries({ queryKey: ["admin-courses"] }); setOpen(null); setReason(""); };
  const approve = useMutation({ mutationFn: (id: string) => api.admin.approveCourse(id), onSuccess: () => { toast.success("Published"); refresh(); }, onError: toast.error });
  const reject = useMutation({ mutationFn: (id: string) => api.admin.rejectCourse(id, reason), onSuccess: () => { toast.info("Sent back to instructor"); refresh(); }, onError: toast.error });
  return (
    <div className="space-y-4">
      <div className="flex items-center justify-between"><h1 className="text-2xl font-bold">Course review</h1>
        <Select aria-label="Status" className="w-40" value={status} onChange={(e) => setStatus(e.target.value)}>{["IN_REVIEW", "PUBLISHED", "REJECTED", "ARCHIVED", "DRAFT"].map((s) => <option key={s}>{s}</option>)}</Select></div>
      {list.isLoading ? <Spinner /> : !list.data?.items.length ? <EmptyState title="Review queue is empty" /> : list.data.items.map((c) => (
        <Card key={c.id} className="flex items-center justify-between p-4">
          <div><p className="font-semibold">{c.title}</p><p className="text-xs text-slate-500">{formatMoney(c.priceMinor)} · {formatDuration(c.durationSeconds)} · submitted {formatDate(c.submittedAt)}</p></div>
          <Button size="sm" variant="secondary" onClick={() => setOpen(c)}>Review</Button>
        </Card>
      ))}
      <Modal open={!!open} onClose={() => setOpen(null)} title={open?.title ?? ""}>
        {open && (
          <div className="max-h-[70vh] space-y-3 overflow-y-auto text-sm">
            <p>{open.subtitle}</p>
            <p className="whitespace-pre-line text-slate-700">{open.description}</p>
            <ul className="space-y-1">{open.sections.flatMap((s) => s.lessons).map((l) => (
              <li key={l.id} className="flex items-center justify-between rounded border p-2"><span><Badge>{l.type}</Badge> {l.title}</span>
                {l.type === "VIDEO" && l.mediaAssetId && <button className="text-brand-700 underline" onClick={async () => setPreview(await api.studio.previewMedia(l.mediaAssetId!))}>Watch</button>}</li>
            ))}</ul>
            {preview && <VideoPlayer grant={preview} title="Review" />}
            {open.status === "IN_REVIEW" && (
              <>
                <Textarea aria-label="Feedback for instructor" placeholder="Required when requesting changes" value={reason} onChange={(e) => setReason(e.target.value)} />
                <div className="flex gap-2"><Button loading={approve.isPending} onClick={() => approve.mutate(open.id)}>Approve &amp; publish</Button>
                  <Button variant="secondary" disabled={!reason} loading={reject.isPending} onClick={() => reject.mutate(open.id)}>Request changes</Button></div>
              </>
            )}
          </div>
        )}
      </Modal>
    </div>
  );
}
