"use client";

import Link from "next/link";
import { useParams } from "next/navigation";
import { useMemo, useRef, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { formatClock, formatDate, formatDuration, type PlayerLesson } from "@lms/api-client";
import { CheckCircle2, Circle, Lock, Download } from "lucide-react";
import { useApi } from "@/lib/api";
import { toast } from "@/lib/toast";
import { RequireAuth } from "@/components/RequireAuth";
import { VideoPlayer } from "@/components/VideoPlayer";
import { Badge, Button, Card, ErrorState, Input, Progress, Spinner, buttonVariants } from "@/components/ui";

function Player() {
  const { courseId } = useParams<{ courseId: string }>();
  const api = useApi();
  const qc = useQueryClient();
  const player = useQuery({ queryKey: ["player", courseId], queryFn: () => api.learn.player(courseId) });
  const [current, setCurrent] = useState<string | null>(null);
  const [tab, setTab] = useState<"overview" | "bookmarks" | "assessments" | "announcements">("overview");
  const [sessionId] = useState(() => crypto.randomUUID());
  const lessonId = current ?? player.data?.resumeLessonId ?? player.data?.lessons.find((l) => !l.locked)?.id ?? null;
  const lessonMeta = player.data?.lessons.find((l) => l.id === lessonId);
  const lesson = useQuery({ queryKey: ["lesson", lessonId], queryFn: () => api.learn.lesson(lessonId!), enabled: !!lessonId && !lessonMeta?.locked, staleTime: 60 * 60_000 });
  const lastPosition = useRef(0);

  const progress = useMutation({
    mutationFn: (v: { position: number; delta: number; completed?: boolean }) => api.learn.progress(lessonId!, v.position, v.delta, v.completed),
    onSuccess: (r) => {
      qc.setQueryData(["player", courseId], (old: typeof player.data) => old && ({
        ...old, progressPercent: r.courseProgressPercent,
        lessons: old.lessons.map((l) => l.id === r.lessonId ? { ...l, completed: r.completed, positionSeconds: r.positionSeconds } : l),
      }));
      if (r.courseCompleted) toast.success("Course complete! Your certificate is being issued.");
    },
  });

  function onProgress(position: number, delta: number) {
    lastPosition.current = position;
    if (!lessonId || !player.data?.hasAccess) return;
    progress.mutate({ position, delta });
    void api.learn.watchEvents([{ lessonId, sessionId, type: "HEARTBEAT", positionSeconds: position, watchedSeconds: Math.min(delta, 60), occurredAt: new Date().toISOString() }]).catch(() => {});
  }

  const sections = useMemo(() => {
    const map = new Map<string, PlayerLesson[]>();
    player.data?.lessons.forEach((l) => map.set(l.sectionId, [...(map.get(l.sectionId) ?? []), l]));
    return [...map.values()];
  }, [player.data]);

  if (player.isLoading) return <Spinner />;
  if (player.error) return <div className="p-8"><ErrorState error={player.error} retry={() => player.refetch()} /></div>;
  const p = player.data!;
  const idx = p.lessons.findIndex((l) => l.id === lessonId);
  const next = p.lessons.slice(idx + 1).find((l) => !l.locked);

  return (
    <div className="grid min-h-[calc(100vh-4rem)] lg:grid-cols-[1fr_360px]">
      <div className="space-y-4 p-4 lg:p-6">
        {!p.hasAccess && (
          <div className="rounded-lg border border-amber-300 bg-amber-50 p-4 text-sm">
            You&apos;re viewing free previews. <Link href={`/courses/${p.slug}`} className="font-medium underline">Enroll to unlock all lessons.</Link>
          </div>
        )}
        {lessonMeta?.locked ? (
          <Card className="flex aspect-video items-center justify-center"><p className="flex items-center gap-2 text-slate-600"><Lock aria-hidden /> This lesson is locked</p></Card>
        ) : lesson.isLoading ? <Spinner /> : lesson.error ? <ErrorState error={lesson.error} retry={() => lesson.refetch()} /> : lesson.data && (
          <>
            {lesson.data.playback && (
              <VideoPlayer key={lesson.data.id} grant={lesson.data.playback} title={lesson.data.title} startAt={lessonMeta?.completed ? 0 : lessonMeta?.positionSeconds ?? 0}
                           onProgress={onProgress} onEnded={(pos) => p.hasAccess && progress.mutate({ position: pos, delta: 0, completed: true })} />
            )}
            {lesson.data.type === "ARTICLE" && (
              <Card className="p-6"><article className="prose-article whitespace-pre-wrap">{lesson.data.articleBody}</article></Card>
            )}
            <div className="flex flex-wrap items-center justify-between gap-3">
              <h1 className="text-xl font-bold">{lesson.data.title}</h1>
              <div className="flex gap-2">
                {p.hasAccess && lesson.data.type !== "VIDEO" && !lessonMeta?.completed && (
                  <Button variant="secondary" onClick={() => progress.mutate({ position: 0, delta: 0, completed: true })}>Mark complete</Button>
                )}
                {next && <Button onClick={() => setCurrent(next.id)}>Next lesson</Button>}
              </div>
            </div>
            {lesson.data.resources.length > 0 && (
              <Card className="p-4">
                <h2 className="mb-2 font-semibold">Resources</h2>
                <ul className="space-y-1">{lesson.data.resources.map((r) => (
                  <li key={r.assetId}><DownloadLink lessonId={lesson.data!.id} assetId={r.assetId} filename={r.filename} /></li>
                ))}</ul>
              </Card>
            )}
          </>
        )}
        <div role="tablist" className="flex gap-1 border-b border-slate-200">
          {(["overview", "bookmarks", "assessments", "announcements"] as const).map((t) => (
            <button key={t} role="tab" aria-selected={tab === t} onClick={() => setTab(t)}
                    className={`px-4 py-2 text-sm capitalize ${tab === t ? "border-b-2 border-brand-600 font-medium" : "text-slate-600"}`}>{t}</button>
          ))}
        </div>
        <div role="tabpanel">
          {tab === "overview" && <p className="text-sm text-slate-600">{p.title} · {p.progressPercent}% complete</p>}
          {tab === "bookmarks" && p.hasAccess && lessonId && <Bookmarks courseId={courseId} lessonId={lessonId} position={() => lastPosition.current} onJump={setCurrent} />}
          {tab === "assessments" && p.hasAccess && <Assessments courseId={courseId} />}
          {tab === "announcements" && p.hasAccess && <Announcements courseId={courseId} />}
        </div>
      </div>
      <aside className="border-l border-slate-200 bg-white" aria-label="Course content">
        <div className="border-b border-slate-200 p-4">
          <p className="font-semibold">{p.title}</p>
          <div className="mt-2"><Progress value={p.progressPercent} label="Course progress" /></div>
          <p className="mt-1 text-xs text-slate-500">{p.progressPercent}% complete</p>
        </div>
        <nav className="max-h-[calc(100vh-10rem)] overflow-y-auto">
          {sections.map((ls, i) => (
            <ul key={i} className="border-b border-slate-100">
              {ls.map((l) => (
                <li key={l.id}>
                  <button disabled={l.locked} onClick={() => setCurrent(l.id)} aria-current={l.id === lessonId ? "true" : undefined}
                          className={`flex w-full items-start gap-3 px-4 py-3 text-left text-sm ${l.id === lessonId ? "bg-brand-50" : "hover:bg-slate-50"} disabled:opacity-60`}>
                    {l.locked ? <Lock className="mt-0.5 h-4 w-4 shrink-0" aria-label="Locked" /> : l.completed
                      ? <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-emerald-600" aria-label="Completed" /> : <Circle className="mt-0.5 h-4 w-4 shrink-0 text-slate-400" aria-label="Not completed" />}
                    <span className="flex-1">{l.title}<span className="block text-xs text-slate-500">{l.type.toLowerCase()} · {formatDuration(l.durationSeconds)}</span></span>
                    {l.preview && !p.hasAccess && <Badge tone="brand">Preview</Badge>}
                  </button>
                </li>
              ))}
            </ul>
          ))}
        </nav>
      </aside>
    </div>
  );
}

function DownloadLink({ lessonId, assetId, filename }: { lessonId: string; assetId: string; filename: string }) {
  const api = useApi();
  return (
    <button className="flex items-center gap-2 text-sm text-brand-700 underline" onClick={async () => {
      try {
        const { url } = await api.learn.resourceLink(lessonId, assetId);
        window.location.assign(url);
      } catch (e) { toast.error(e); }
    }}><Download className="h-4 w-4" aria-hidden />{filename}</button>
  );
}

function Bookmarks({ courseId, lessonId, position, onJump }: { courseId: string; lessonId: string; position: () => number; onJump: (id: string) => void }) {
  const api = useApi();
  const qc = useQueryClient();
  const [note, setNote] = useState("");
  const list = useQuery({ queryKey: ["bookmarks", courseId], queryFn: () => api.learn.bookmarks(courseId) });
  const add = useMutation({ mutationFn: () => api.learn.addBookmark(lessonId, position(), note || undefined), onSuccess: () => { setNote(""); qc.invalidateQueries({ queryKey: ["bookmarks", courseId] }); }, onError: toast.error });
  const del = useMutation({ mutationFn: (id: string) => api.learn.deleteBookmark(id), onSuccess: () => qc.invalidateQueries({ queryKey: ["bookmarks", courseId] }) });
  return (
    <div className="space-y-3">
      <form className="flex gap-2" onSubmit={(e) => { e.preventDefault(); add.mutate(); }}>
        <Input aria-label="Bookmark note" placeholder="Add a note at the current time" value={note} onChange={(e) => setNote(e.target.value)} maxLength={1000} />
        <Button loading={add.isPending}>Bookmark</Button>
      </form>
      <ul className="space-y-2">{list.data?.map((b) => (
        <li key={b.id} className="flex items-center justify-between rounded-lg border border-slate-200 bg-white p-3 text-sm">
          <button className="text-left" onClick={() => onJump(b.lessonId)}><span className="font-mono text-brand-700">{formatClock(b.positionSeconds)}</span> {b.note}</button>
          <button className="text-xs text-red-600" onClick={() => del.mutate(b.id)}>Delete</button>
        </li>
      ))}</ul>
    </div>
  );
}

function Assessments({ courseId }: { courseId: string }) {
  const api = useApi();
  const list = useQuery({ queryKey: ["assessments", courseId], queryFn: () => api.learn.assessments(courseId) });
  if (!list.data?.length) return <p className="text-sm text-slate-600">No assessments in this course.</p>;
  return (
    <ul className="space-y-2">{list.data.map((a) => (
      <li key={a.id} className="flex items-center justify-between rounded-lg border border-slate-200 bg-white p-3">
        <div><p className="font-medium">{a.title}</p><p className="text-xs text-slate-500">Pass mark {a.passPercent}% · {a.attemptsUsed}/{a.maxAttempts} attempts{a.bestPercent !== undefined && a.bestPercent !== null ? ` · best ${a.bestPercent}%` : ""}</p></div>
        {a.passed ? <Badge tone="success">Passed</Badge> : a.attemptsUsed >= a.maxAttempts ? <Badge tone="danger">No attempts left</Badge>
          : <Link className={buttonVariants({ size: "sm" })} href={`/learn/${courseId}/assessments/${a.id}`}>Start</Link>}
      </li>
    ))}</ul>
  );
}

function Announcements({ courseId }: { courseId: string }) {
  const api = useApi();
  const list = useQuery({ queryKey: ["announcements", courseId], queryFn: () => api.learn.announcements(courseId) });
  if (!list.data?.items.length) return <p className="text-sm text-slate-600">No announcements yet.</p>;
  return <ul className="space-y-3">{list.data.items.map((a) => (
    <li key={a.id} className="rounded-lg border border-slate-200 bg-white p-4"><p className="font-medium">{a.title}</p><p className="text-xs text-slate-500">{formatDate(a.createdAt)}</p><p className="mt-2 whitespace-pre-line text-sm">{a.body}</p></li>
  ))}</ul>;
}

export default function LearnCoursePage() {
  return <RequireAuth><Player /></RequireAuth>;
}
