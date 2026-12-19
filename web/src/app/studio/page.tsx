"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { useMutation, useQuery } from "@tanstack/react-query";
import { formatDate, formatMoney } from "@lms/api-client";
import { useApi } from "@/lib/api";
import { toast } from "@/lib/toast";
import { Badge, Button, Card, EmptyState, Field, Input, Modal, Spinner } from "@/components/ui";

const statusTone = (s: string) => (s === "PUBLISHED" ? "success" : s === "IN_REVIEW" ? "warning" : s === "REJECTED" ? "danger" : "neutral") as "success" | "warning" | "danger" | "neutral";

export default function StudioHome() {
  const api = useApi();
  const router = useRouter();
  const courses = useQuery({ queryKey: ["studio-courses"], queryFn: () => api.studio.courses() });
  const [open, setOpen] = useState(false);
  const [title, setTitle] = useState("");
  const create = useMutation({ mutationFn: () => api.studio.create({ title }), onSuccess: (c) => router.push(`/studio/courses/${c.id}`), onError: toast.error });
  return (
    <div>
      <div className="mb-6 flex items-center justify-between"><h1 className="text-2xl font-bold">Your courses</h1><Button onClick={() => setOpen(true)}>New course</Button></div>
      {courses.isLoading ? <Spinner /> : !courses.data?.items.length ? <EmptyState title="Create your first course" description="Start with a working title; you can change everything later." action={<Button onClick={() => setOpen(true)}>New course</Button>} /> : (
        <div className="space-y-3">{courses.data.items.map((c) => (
          <Card key={c.id} className="flex items-center gap-4 p-4">
            <div className="h-16 w-28 shrink-0 overflow-hidden rounded bg-slate-200">{c.thumbnailUrl && <img src={c.thumbnailUrl} alt="" className="h-full w-full object-cover" />}</div>
            <div className="flex-1">
              <Link href={`/studio/courses/${c.id}`} className="font-semibold hover:underline">{c.title}</Link>
              <p className="text-xs text-slate-500">{formatMoney(c.priceMinor)} · {c.enrollmentCount} learners · updated {formatDate(c.updatedAt)}</p>
            </div>
            <Badge tone={statusTone(c.status)}>{c.status.replace("_", " ")}</Badge>
          </Card>
        ))}</div>
      )}
      <Modal open={open} onClose={() => setOpen(false)} title="New course">
        <form onSubmit={(e) => { e.preventDefault(); create.mutate(); }} className="space-y-4">
          <Field label="Working title" htmlFor="t"><Input id="t" required minLength={5} maxLength={160} value={title} onChange={(e) => setTitle(e.target.value)} /></Field>
          <Button loading={create.isPending}>Create course</Button>
        </form>
      </Modal>
    </div>
  );
}
