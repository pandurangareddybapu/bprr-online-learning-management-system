"use client";

import Link from "next/link";
import { useParams } from "next/navigation";
import { useEffect, useState } from "react";
import { useForm } from "react-hook-form";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { formatDuration, type LessonType, type StudioCourse, type StudioLesson } from "@lms/api-client";
import { useApi } from "@/lib/api";
import { toast } from "@/lib/toast";
import { Uploader } from "@/components/Uploader";
import { VideoPlayer } from "@/components/VideoPlayer";
import { Badge, Button, Card, ErrorState, Field, Input, Modal, Select, Spinner, Textarea } from "@/components/ui";

type Tab = "details" | "curriculum" | "assessments" | "publish";

export default function CourseEditor() {
  const { id } = useParams<{ id: string }>();
  const api = useApi();
  const course = useQuery({
    queryKey: ["studio-course", id], queryFn: () => api.studio.course(id),
    refetchInterval: (q) => (q.state.data?.sections.some((s) => s.lessons.some((l) => l.status === "PROCESSING")) ? 5000 : false),
  });
  const [tab, setTab] = useState<Tab>("details");
  if (course.isLoading) return <Spinner />;
  if (course.error) return <ErrorState error={course.error} />;
  const c = course.data!;
  const locked = c.status === "IN_REVIEW";
  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div><h1 className="text-2xl font-bold">{c.title}</h1><p className="text-sm text-slate-500">Status: <Badge>{c.status}</Badge>{c.publishedVersion > 0 && ` · v${c.publishedVersion}`}</p></div>
        {c.status === "PUBLISHED" && <Link className="text-sm text-brand-700 underline" href={`/courses/${c.slug}`}>View public page</Link>}
      </div>
      {c.rejectionReason && c.status !== "PUBLISHED" && <p role="alert" className="rounded-lg bg-amber-50 p-3 text-sm text-amber-900">Reviewer feedback: {c.rejectionReason}</p>}
      {locked && <p className="rounded-lg bg-slate-100 p-3 text-sm">This course is under review and can&apos;t be edited until a decision is made.</p>}
      <div role="tablist" className="flex gap-1 border-b border-slate-200">
        {(["details", "curriculum", "assessments", "publish"] as Tab[]).map((t) => (
          <button key={t} role="tab" aria-selected={tab === t} onClick={() => setTab(t)} className={`px-4 py-2 text-sm capitalize ${tab === t ? "border-b-2 border-brand-600 font-medium" : "text-slate-600"}`}>{t}</button>
        ))}
      </div>
      <div role="tabpanel">
        {tab === "details" && <Details course={c} disabled={locked} />}
        {tab === "curriculum" && <Curriculum course={c} disabled={locked} />}
        {tab === "assessments" && <Assessments course={c} />}
        {tab === "publish" && <Publish course={c} />}
      </div>
    </div>
  );
}

function Details({ course, disabled }: { course: StudioCourse; disabled: boolean }) {
  const api = useApi();
  const qc = useQueryClient();
  const cats = useQuery({ queryKey: ["categories"], queryFn: () => api.catalog.categories() });
  const form = useForm({ defaultValues: { ...course, price: course.priceMinor / 100, outcomesText: course.outcomes.join("\n"), requirementsText: course.requirements.join("\n") } });
  useEffect(() => form.reset({ ...course, price: course.priceMinor / 100, outcomesText: course.outcomes.join("\n"), requirementsText: course.requirements.join("\n") }), [course, form]);
  const save = useMutation({
    mutationFn: (v: any) => api.studio.update(course.id, {
      title: v.title, subtitle: v.subtitle || undefined, description: v.description || undefined, language: v.language, level: v.level,
      categoryId: v.categoryId || undefined, priceMinor: Math.round(Number(v.price) * 100), subscriptionEligible: v.subscriptionEligible,
      outcomes: String(v.outcomesText).split("\n").map((s: string) => s.trim()).filter(Boolean),
      requirements: String(v.requirementsText).split("\n").map((s: string) => s.trim()).filter(Boolean),
    }),
    onSuccess: () => { toast.success("Saved"); qc.invalidateQueries({ queryKey: ["studio-course", course.id] }); },
    onError: toast.error,
  });
  return (
    <Card className="p-6">
      <form className="grid gap-4 md:grid-cols-2" onSubmit={form.handleSubmit((v) => save.mutate(v))}>
        <fieldset disabled={disabled} className="contents">
          <div className="md:col-span-2"><Field label="Title" htmlFor="title"><Input id="title" required minLength={5} maxLength={160} {...form.register("title")} /></Field></div>
          <div className="md:col-span-2"><Field label="Subtitle" htmlFor="sub"><Input id="sub" maxLength={250} {...form.register("subtitle")} /></Field></div>
          <div className="md:col-span-2"><Field label="Description" htmlFor="desc" hint="At least 100 characters"><Textarea id="desc" rows={8} {...form.register("description")} /></Field></div>
          <Field label="Category" htmlFor="cat"><Select id="cat" {...form.register("categoryId")}><option value="">Choose...</option>{cats.data?.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}</Select></Field>
          <Field label="Level" htmlFor="lvl"><Select id="lvl" {...form.register("level")}><option value="BEGINNER">Beginner</option><option value="INTERMEDIATE">Intermediate</option><option value="ADVANCED">Advanced</option><option value="ALL_LEVELS">All levels</option></Select></Field>
          <Field label="Language" htmlFor="lang"><Select id="lang" {...form.register("language")}><option value="en">English</option><option value="hi">Hindi</option><option value="ta">Tamil</option><option value="te">Telugu</option><option value="kn">Kannada</option><option value="mr">Marathi</option><option value="bn">Bengali</option></Select></Field>
          <Field label="Price (INR, incl. GST)" htmlFor="price" hint="0 for free, otherwise 49 - 50,000"><Input id="price" type="number" min={0} step="1" {...form.register("price")} /></Field>
          <label className="flex items-center gap-2 text-sm md:col-span-2"><input type="checkbox" {...form.register("subscriptionEligible")} /> Include in Plus subscription (earn from subscriber watch time)</label>
          <Field label="Learning outcomes (one per line)" htmlFor="out"><Textarea id="out" rows={5} {...form.register("outcomesText")} /></Field>
          <Field label="Requirements (one per line)" htmlFor="req"><Textarea id="req" rows={5} {...form.register("requirementsText")} /></Field>
          <div className="space-y-2 md:col-span-2">
            <p className="text-sm font-medium">Thumbnail (1280x720 recommended)</p>
            
            {course.thumbnailUrl && <img src={course.thumbnailUrl} alt="Current thumbnail" className="h-32 rounded border" />}
            <Uploader courseId={course.id} purpose="THUMBNAIL" label="Upload thumbnail" onDone={() => qc.invalidateQueries({ queryKey: ["studio-course", course.id] })} />
          </div>
          <div className="md:col-span-2"><Button loading={save.isPending}>Save details</Button></div>
        </fieldset>
      </form>
    </Card>
  );
}

function Curriculum({ course, disabled }: { course: StudioCourse; disabled: boolean }) {
  const api = useApi();
  const qc = useQueryClient();
  const refresh = () => qc.invalidateQueries({ queryKey: ["studio-course", course.id] });
  const [section, setSection] = useState("");
  const addSection = useMutation({ mutationFn: () => api.studio.addSection(course.id, section), onSuccess: () => { setSection(""); refresh(); }, onError: toast.error });
  return (
    <div className="space-y-4">
      {course.sections.map((s) => <SectionCard key={s.id} course={course} section={s} disabled={disabled} refresh={refresh} />)}
      {!disabled && (
        <form className="flex gap-2" onSubmit={(e) => { e.preventDefault(); addSection.mutate(); }}>
          <Input aria-label="New section title" placeholder="New section title" required value={section} onChange={(e) => setSection(e.target.value)} />
          <Button variant="secondary" loading={addSection.isPending}>Add section</Button>
        </form>
      )}
    </div>
  );
}

function SectionCard({ course, section, disabled, refresh }: { course: StudioCourse; section: StudioCourse["sections"][number]; disabled: boolean; refresh: () => void }) {
  const api = useApi();
  const [title, setTitle] = useState("");
  const [type, setType] = useState<LessonType>("VIDEO");
  const add = useMutation({ mutationFn: () => api.studio.addLesson(section.id, title, type), onSuccess: () => { setTitle(""); refresh(); }, onError: toast.error });
  const del = useMutation({ mutationFn: () => api.studio.deleteSection(section.id), onSuccess: refresh, onError: toast.error });
  const move = useMutation({
    mutationFn: ({ from, to }: { from: number; to: number }) => {
      const ids = section.lessons.map((l) => l.id);
      const [x] = ids.splice(from, 1);
      ids.splice(to, 0, x);
      return api.studio.reorderLessons(section.id, ids);
    },
    onSuccess: refresh, onError: toast.error,
  });
  return (
    <Card className="p-4">
      <div className="mb-3 flex items-center justify-between"><h3 className="font-semibold">{section.title}</h3>
        {!disabled && section.lessons.length === 0 && <button className="text-xs text-red-600" onClick={() => del.mutate()}>Delete section</button>}</div>
      <ul className="space-y-2">
        {section.lessons.map((l, i) => (
          <LessonRow key={l.id} course={course} lesson={l} disabled={disabled} refresh={refresh}
                     onUp={i > 0 ? () => move.mutate({ from: i, to: i - 1 }) : undefined}
                     onDown={i < section.lessons.length - 1 ? () => move.mutate({ from: i, to: i + 1 }) : undefined} />
        ))}
      </ul>
      {!disabled && (
        <form className="mt-3 flex gap-2" onSubmit={(e) => { e.preventDefault(); add.mutate(); }}>
          <Input aria-label="Lesson title" placeholder="Lesson title" required value={title} onChange={(e) => setTitle(e.target.value)} />
          <Select aria-label="Lesson type" className="w-36" value={type} onChange={(e) => setType(e.target.value as LessonType)}>
            <option value="VIDEO">Video</option><option value="ARTICLE">Article</option><option value="RESOURCE">Resource</option><option value="QUIZ">Quiz</option>
          </Select>
          <Button variant="secondary" loading={add.isPending}>Add lesson</Button>
        </form>
      )}
    </Card>
  );
}

function LessonRow({ course, lesson, disabled, refresh, onUp, onDown }: { course: StudioCourse; lesson: StudioLesson; disabled: boolean; refresh: () => void; onUp?: () => void; onDown?: () => void }) {
  const api = useApi();
  const [editing, setEditing] = useState(false);
  const [body, setBody] = useState(lesson.articleBody ?? "");
  const [preview, setPreview] = useState<any>(null);
  const update = useMutation({ mutationFn: (b: Parameters<typeof api.studio.updateLesson>[1]) => api.studio.updateLesson(lesson.id, b), onSuccess: () => { refresh(); setEditing(false); }, onError: toast.error });
  const del = useMutation({ mutationFn: () => api.studio.deleteLesson(lesson.id), onSuccess: refresh, onError: toast.error });
  const tone = lesson.status === "READY" ? "success" : lesson.status === "FAILED" ? "danger" : lesson.status === "PROCESSING" ? "warning" : "neutral";
  return (
    <li className="rounded-lg border border-slate-200 p-3">
      <div className="flex flex-wrap items-center gap-2">
        <div className="flex flex-col">
          <button aria-label="Move up" disabled={!onUp || disabled} onClick={onUp} className="text-xs disabled:opacity-30">▲</button>
          <button aria-label="Move down" disabled={!onDown || disabled} onClick={onDown} className="text-xs disabled:opacity-30">▼</button>
        </div>
        <Badge>{lesson.type.toLowerCase()}</Badge>
        <span className="flex-1 font-medium">{lesson.title}</span>
        <span className="text-xs text-slate-500">{formatDuration(lesson.durationSeconds)}</span>
        <Badge tone={tone}>{lesson.status.toLowerCase()}</Badge>
        <label className="flex items-center gap-1 text-xs"><input type="checkbox" disabled={disabled} checked={lesson.preview} onChange={(e) => update.mutate({ preview: e.target.checked })} /> Free preview</label>
        {lesson.type === "VIDEO" && lesson.status === "READY" && lesson.mediaAssetId && (
          <button className="text-xs text-brand-700 underline" onClick={async () => setPreview(await api.studio.previewMedia(lesson.mediaAssetId!))}>Watch</button>
        )}
        {!disabled && <button className="text-xs text-red-600" onClick={() => confirm("Delete this lesson?") && del.mutate()}>Delete</button>}
      </div>
      {!disabled && (
        <div className="mt-2 flex flex-wrap gap-3 pl-6">
          {lesson.type === "VIDEO" && <Uploader courseId={course.id} purpose="LESSON_VIDEO" lessonId={lesson.id} label={lesson.mediaAssetId ? "Replace video" : "Upload video"} onDone={refresh} />}
          {lesson.type === "ARTICLE" && <Button size="sm" variant="secondary" onClick={() => setEditing(!editing)}>{editing ? "Close editor" : "Edit article"}</Button>}
          <Uploader courseId={course.id} purpose="RESOURCE" lessonId={lesson.id} label="Attach resource" onDone={refresh} />
        </div>
      )}
      {lesson.resources.length > 0 && <p className="mt-2 pl-6 text-xs text-slate-600">Resources: {lesson.resources.map((r) => r.title).join(", ")}</p>}
      {editing && (
        <div className="mt-3 space-y-2 pl-6">
          <Textarea aria-label="Article body" rows={12} value={body} onChange={(e) => setBody(e.target.value)} />
          <Button size="sm" loading={update.isPending} onClick={() => update.mutate({ articleBody: body })}>Save article</Button>
        </div>
      )}
      <Modal open={!!preview} onClose={() => setPreview(null)} title={lesson.title}>{preview && <VideoPlayer grant={preview} title={lesson.title} />}</Modal>
    </li>
  );
}

type Q = { type: "SINGLE_CHOICE" | "MULTIPLE_CHOICE" | "TRUE_FALSE"; prompt: string; points: number; options: { text: string; correct: boolean }[] };

function Assessments({ course }: { course: StudioCourse }) {
  const api = useApi();
  const qc = useQueryClient();
  const list = useQuery({ queryKey: ["studio-assessments", course.id], queryFn: () => api.studio.assessments(course.id) });
  const refresh = () => qc.invalidateQueries({ queryKey: ["studio-assessments", course.id] });
  const [title, setTitle] = useState("");
  const create = useMutation({ mutationFn: () => api.studio.createAssessment(course.id, { title, type: "QUIZ", passPercent: 70 }), onSuccess: () => { setTitle(""); refresh(); }, onError: toast.error });
  return (
    <div className="space-y-4">
      {list.data?.map((a: any) => <QuizEditor key={a.id} assessment={a} onSaved={refresh} />)}
      <form className="flex gap-2" onSubmit={(e) => { e.preventDefault(); create.mutate(); }}>
        <Input aria-label="Quiz title" placeholder="New quiz title" required value={title} onChange={(e) => setTitle(e.target.value)} />
        <Button variant="secondary" loading={create.isPending}>Add quiz</Button>
      </form>
    </div>
  );
}

function QuizEditor({ assessment, onSaved }: { assessment: any; onSaved: () => void }) {
  const api = useApi();
  const [questions, setQuestions] = useState<Q[]>(assessment.questions.map((q: any) => ({ type: q.type, prompt: q.prompt, points: q.points, options: q.options.map((o: any) => ({ text: o.text, correct: o.correct })) })));
  const save = useMutation({ mutationFn: () => api.studio.saveQuestions(assessment.id, questions), onSuccess: () => { toast.success("Questions saved"); onSaved(); }, onError: toast.error });
  const publish = useMutation({ mutationFn: () => api.studio.publishAssessment(assessment.id, !assessment.published), onSuccess: onSaved, onError: toast.error });
  const set = (i: number, q: Partial<Q>) => setQuestions(questions.map((x, j) => (j === i ? { ...x, ...q } : x)));
  return (
    <Card className="space-y-3 p-4">
      <div className="flex items-center justify-between"><h3 className="font-semibold">{assessment.title}</h3>
        <div className="flex items-center gap-2"><Badge tone={assessment.published ? "success" : "neutral"}>{assessment.published ? "published" : "draft"}</Badge>
          <Button size="sm" variant="secondary" loading={publish.isPending} onClick={() => publish.mutate()}>{assessment.published ? "Unpublish" : "Publish"}</Button></div></div>
      {questions.map((q, i) => (
        <div key={i} className="space-y-2 rounded-lg border border-slate-200 p-3">
          <div className="flex gap-2">
            <Input aria-label={`Question ${i + 1}`} placeholder={`Question ${i + 1}`} value={q.prompt} onChange={(e) => set(i, { prompt: e.target.value })} />
            <Select aria-label="Question type" className="w-44" value={q.type} onChange={(e) => set(i, { type: e.target.value as Q["type"] })}>
              <option value="SINGLE_CHOICE">Single choice</option><option value="MULTIPLE_CHOICE">Multiple choice</option><option value="TRUE_FALSE">True / false</option>
            </Select>
            <button aria-label="Remove question" className="text-red-600" onClick={() => setQuestions(questions.filter((_, j) => j !== i))}>✕</button>
          </div>
          {q.options.map((o, k) => (
            <div key={k} className="flex items-center gap-2 pl-4">
              <input type={q.type === "MULTIPLE_CHOICE" ? "checkbox" : "radio"} aria-label="Correct answer" checked={o.correct} name={`q${assessment.id}${i}`}
                     onChange={(e) => set(i, { options: q.options.map((x, m) => ({ ...x, correct: q.type === "MULTIPLE_CHOICE" ? (m === k ? e.target.checked : x.correct) : m === k })) })} />
              <Input aria-label={`Option ${k + 1}`} value={o.text} onChange={(e) => set(i, { options: q.options.map((x, m) => (m === k ? { ...x, text: e.target.value } : x)) })} />
            </div>
          ))}
          <button className="pl-4 text-xs text-brand-700" onClick={() => set(i, { options: [...q.options, { text: "", correct: false }] })}>+ Add option</button>
        </div>
      ))}
      <div className="flex gap-2">
        <Button size="sm" variant="secondary" onClick={() => setQuestions([...questions, { type: "SINGLE_CHOICE", prompt: "", points: 1, options: [{ text: "", correct: true }, { text: "", correct: false }] }])}>Add question</Button>
        <Button size="sm" loading={save.isPending} onClick={() => save.mutate()}>Save questions</Button>
      </div>
    </Card>
  );
}

function Publish({ course }: { course: StudioCourse }) {
  const api = useApi();
  const qc = useQueryClient();
  const readiness = useQuery({ queryKey: ["readiness", course.id], queryFn: () => api.studio.readiness(course.id) });
  const refresh = () => { qc.invalidateQueries({ queryKey: ["studio-course", course.id] }); readiness.refetch(); };
  const submit = useMutation({ mutationFn: () => api.studio.submit(course.id), onSuccess: () => { toast.success("Submitted for review"); refresh(); }, onError: toast.error });
  const reopen = useMutation({ mutationFn: () => api.studio.reopen(course.id), onSuccess: refresh, onError: toast.error });
  const [reason, setReason] = useState("");
  const unpublish = useMutation({ mutationFn: () => api.studio.unpublish(course.id, reason), onSuccess: refresh, onError: toast.error });
  const [annTitle, setAnnTitle] = useState("");
  const [annBody, setAnnBody] = useState("");
  const announce = useMutation({ mutationFn: () => api.studio.announce(course.id, annTitle, annBody), onSuccess: () => { toast.success("Announcement sent"); setAnnTitle(""); setAnnBody(""); }, onError: toast.error });
  return (
    <div className="space-y-4">
      <Card className="p-6">
        <h2 className="mb-3 text-lg font-semibold">Publishing checklist</h2>
        {readiness.data?.ready ? <p className="text-emerald-700">Everything looks good.</p> : (
          <ul className="list-disc space-y-1 pl-6 text-sm text-amber-800">{readiness.data?.problems.map((p) => <li key={p}>{p}</li>)}</ul>
        )}
        <div className="mt-4 flex gap-2">
          {(course.status === "DRAFT" || course.status === "REJECTED") && <Button disabled={!readiness.data?.ready} loading={submit.isPending} onClick={() => submit.mutate()}>Submit for review</Button>}
          {course.status === "ARCHIVED" && <Button variant="secondary" loading={reopen.isPending} onClick={() => reopen.mutate()}>Reopen as draft</Button>}
        </div>
      </Card>
      {course.status === "PUBLISHED" && (
        <>
          <Card className="space-y-3 p-6">
            <h2 className="text-lg font-semibold">Announcement to learners</h2>
            <Input aria-label="Announcement title" placeholder="Title" value={annTitle} onChange={(e) => setAnnTitle(e.target.value)} />
            <Textarea aria-label="Announcement" placeholder="Message" value={annBody} onChange={(e) => setAnnBody(e.target.value)} />
            <Button disabled={!annTitle || !annBody} loading={announce.isPending} onClick={() => announce.mutate()}>Send announcement</Button>
          </Card>
          <Card className="space-y-3 p-6">
            <h2 className="text-lg font-semibold">Unpublish</h2>
            <p className="text-sm text-slate-600">Removes the course from the catalog. Existing learners keep access.</p>
            <Field label="Reason" htmlFor="ur"><Input id="ur" value={reason} onChange={(e) => setReason(e.target.value)} /></Field>
            <Button variant="danger" disabled={!reason} loading={unpublish.isPending} onClick={() => unpublish.mutate()}>Unpublish course</Button>
          </Card>
        </>
      )}
    </div>
  );
}
