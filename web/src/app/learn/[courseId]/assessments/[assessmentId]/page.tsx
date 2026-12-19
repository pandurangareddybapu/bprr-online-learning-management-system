"use client";

import Link from "next/link";
import { useParams } from "next/navigation";
import { useState } from "react";
import { useMutation, useQuery } from "@tanstack/react-query";
import { useApi } from "@/lib/api";
import { toast } from "@/lib/toast";
import { RequireAuth } from "@/components/RequireAuth";
import { Button, Card, ErrorState, Spinner, Textarea, buttonVariants } from "@/components/ui";

function Quiz() {
  const { courseId, assessmentId } = useParams<{ courseId: string; assessmentId: string }>();
  const api = useApi();
  const a = useQuery({ queryKey: ["assessment", assessmentId], queryFn: () => api.learn.assessment(assessmentId) });
  const [answers, setAnswers] = useState<Record<string, string[]>>({});
  const submit = useMutation({ mutationFn: () => api.learn.submit(assessmentId, answers), onError: toast.error });
  if (a.isLoading) return <Spinner />;
  if (a.error) return <ErrorState error={a.error} />;
  const data = a.data!;
  if (submit.data) {
    const s = submit.data;
    return (
      <Card className="p-8 text-center">
        <h1 className="text-2xl font-bold">{s.status === "PENDING_REVIEW" ? "Submitted for review" : s.passed ? "You passed!" : "Not quite"}</h1>
        {s.percent !== undefined && s.percent !== null && <p className="mt-2 text-4xl font-bold">{s.percent}%</p>}
        <p className="mt-2 text-slate-600">Pass mark: {data.passPercent}%</p>
        <Link href={`/learn/${courseId}`} className={buttonVariants({ className: "mt-6" })}>Back to course</Link>
      </Card>
    );
  }
  const toggle = (qid: string, oid: string, multi: boolean) =>
    setAnswers((prev) => ({ ...prev, [qid]: multi ? (prev[qid]?.includes(oid) ? prev[qid].filter((x) => x !== oid) : [...(prev[qid] ?? []), oid]) : [oid] }));
  const unanswered = data.questions.filter((q) => !answers[q.id]?.length).length;
  return (
    <form className="space-y-6" onSubmit={(e) => { e.preventDefault(); submit.mutate(); }}>
      <div><h1 className="text-2xl font-bold">{data.title}</h1>{data.description && <p className="mt-1 text-slate-600">{data.description}</p>}
        <p className="mt-1 text-sm text-slate-500">{data.questions.length} questions · pass mark {data.passPercent}%{data.timeLimitMinutes ? ` · suggested time ${data.timeLimitMinutes} min` : ""}</p></div>
      {data.questions.map((q, i) => (
        <Card key={q.id} className="p-5">
          <fieldset>
            <legend className="mb-3 font-medium">{i + 1}. {q.prompt} <span className="text-xs text-slate-500">({q.points} pt)</span></legend>
            {q.type === "SHORT_TEXT" ? (
              <Textarea aria-label={`Answer to question ${i + 1}`} value={answers[q.id]?.[0] ?? ""} onChange={(e) => setAnswers({ ...answers, [q.id]: [e.target.value] })} />
            ) : q.options.map((o) => (
              <label key={o.id} className="flex cursor-pointer items-center gap-3 rounded-lg px-2 py-2 hover:bg-slate-50">
                <input type={q.type === "MULTIPLE_CHOICE" ? "checkbox" : "radio"} name={q.id} checked={answers[q.id]?.includes(o.id) ?? false}
                       onChange={() => toggle(q.id, o.id, q.type === "MULTIPLE_CHOICE")} />
                <span>{o.text}</span>
              </label>
            ))}
          </fieldset>
        </Card>
      ))}
      <div className="flex items-center gap-3">
        <Button size="lg" loading={submit.isPending}>Submit answers</Button>
        {unanswered > 0 && <span className="text-sm text-amber-700">{unanswered} unanswered</span>}
      </div>
    </form>
  );
}

export default function AssessmentPage() {
  return <RequireAuth><div className="mx-auto max-w-3xl px-4 py-8"><Quiz /></div></RequireAuth>;
}
