"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ApiError, formatDate, formatMoney, newIdempotencyKey, type CourseDetail, type PlaybackGrant } from "@lms/api-client";
import { useAuth } from "@/lib/auth";
import { useApi, useMe } from "@/lib/api";
import { toast } from "@/lib/toast";
import { Button, Modal, Textarea } from "@/components/ui";
import { VideoPlayer } from "@/components/VideoPlayer";
import { usePayment } from "@/components/PaymentDialog";
import { Rating } from "@/components/Rating";

export function CourseActions({ course }: { course: CourseDetail }) {
  const api = useApi();
  const router = useRouter();
  const qc = useQueryClient();
  const { user, login } = useAuth();
  const { me } = useMe();
  const { pay, dialog } = usePayment();
  const enrollment = useQuery({
    queryKey: ["enrollment", course.id, user?.profile.sub], enabled: !!user,
    queryFn: () => api.me.enrollment(course.id).catch((e) => (e instanceof ApiError && e.status === 404 ? null : Promise.reject(e))),
  });
  const sub = useQuery({ queryKey: ["subscription"], queryFn: () => api.commerce.subscription(), enabled: !!user });
  const [key] = useState(newIdempotencyKey);
  const go = () => router.push(`/learn/${course.id}`);

  const enroll = useMutation({ mutationFn: () => api.learn.enroll(course.id), onSuccess: () => { qc.invalidateQueries({ queryKey: ["enrollment"] }); go(); }, onError: toast.error });
  const addToCart = useMutation({ mutationFn: () => api.commerce.addToCart({ courseId: course.id }), onSuccess: () => { qc.invalidateQueries({ queryKey: ["cart"] }); toast.success("Added to cart"); }, onError: toast.error });
  const buy = useMutation({
    mutationFn: async () => {
      const r = await api.commerce.checkout({ courseIds: [course.id] }, key);
      if (r.order.status === "PAID") return true;
      if (!r.payment) throw new Error("Payment could not be started");
      return pay(r.payment, course.title, { email: me?.email, name: me?.displayName });
    },
    onSuccess: async (ok) => {
      if (!ok) return;
      toast.success("Payment received - setting up your course");
      for (let i = 0; i < 10; i++) {
        const e = await api.me.enrollment(course.id).catch(() => null);
        if (e) return go();
        await new Promise((r) => setTimeout(r, 800));
      }
      router.push("/account/orders");
    },
    onError: toast.error,
  });

  if (!user) {
    return <Button className="w-full" size="lg" onClick={() => login()}>{course.priceMinor === 0 ? "Log in to enroll for free" : "Log in to buy"}</Button>;
  }
  if (enrollment.data) return <Button className="w-full" size="lg" onClick={go}>Go to course</Button>;
  if (me?.id === course.instructor.userId) return <Button className="w-full" variant="secondary" onClick={() => router.push("/studio")}>You teach this course</Button>;
  const plusActive = sub.data && ["ACTIVE", "PAST_DUE"].includes(sub.data.status);

  return (
    <div className="space-y-2">
      <p className="text-3xl font-bold">{formatMoney(course.priceMinor, course.currency)}</p>
      {course.priceMinor > 0 && <p className="text-xs text-slate-500">Inclusive of GST</p>}
      {course.priceMinor === 0 || (course.subscriptionEligible && plusActive) ? (
        <Button className="w-full" size="lg" loading={enroll.isPending} onClick={() => enroll.mutate()}>
          {course.priceMinor === 0 ? "Enroll for free" : "Start learning with Plus"}
        </Button>
      ) : (
        <>
          <Button className="w-full" size="lg" loading={buy.isPending} onClick={() => buy.mutate()}>Buy now</Button>
          <Button className="w-full" variant="secondary" loading={addToCart.isPending} onClick={() => addToCart.mutate()}>Add to cart</Button>
          {course.subscriptionEligible && <p className="text-center text-xs text-slate-600">Or get this and more with <a className="text-brand-600 underline" href="/plans">Plus</a></p>}
        </>
      )}
      <p className="text-center text-xs text-slate-500">30-day refund policy (under 30% watched)</p>
      {dialog}
    </div>
  );
}

export function PreviewButton({ courseId, lessonId, title }: { courseId: string; lessonId: string; title: string }) {
  const api = useApi();
  const [grant, setGrant] = useState<PlaybackGrant | null>(null);
  return (
    <>
      <button className="text-brand-600 underline" onClick={async () => { try { setGrant(await api.catalog.preview(courseId, lessonId)); } catch (e) { toast.error(e); } }}>Preview</button>
      <Modal open={!!grant} onClose={() => setGrant(null)} title={`Preview: ${title}`}>{grant && <VideoPlayer grant={grant} title={title} />}</Modal>
    </>
  );
}

export function Reviews({ courseId }: { courseId: string }) {
  const api = useApi();
  const { user } = useAuth();
  const qc = useQueryClient();
  const reviews = useQuery({ queryKey: ["reviews", courseId], queryFn: () => api.catalog.reviews(courseId) });
  const enrolled = useQuery({ queryKey: ["enrollment", courseId, user?.profile.sub], enabled: !!user, queryFn: () => api.me.enrollment(courseId).catch(() => null) });
  const [rating, setRating] = useState(5);
  const [comment, setComment] = useState("");
  const submit = useMutation({
    mutationFn: () => api.catalog.submitReview(courseId, rating, comment || undefined),
    onSuccess: () => { toast.success("Thanks for your review"); setComment(""); qc.invalidateQueries({ queryKey: ["reviews", courseId] }); },
    onError: toast.error,
  });
  return (
    <section aria-labelledby="reviews">
      <h2 id="reviews" className="mb-3 text-xl font-bold">Reviews</h2>
      {enrolled.data && (
        <form className="mb-6 space-y-2 rounded-xl border border-slate-200 bg-white p-4" onSubmit={(e) => { e.preventDefault(); submit.mutate(); }}>
          <fieldset className="flex items-center gap-1"><legend className="mr-2 text-sm font-medium">Your rating</legend>
            {[1, 2, 3, 4, 5].map((n) => (
              <button type="button" key={n} aria-label={`${n} star${n > 1 ? "s" : ""}`} aria-pressed={rating === n} onClick={() => setRating(n)}
                      className={`text-2xl ${n <= rating ? "text-amber-500" : "text-slate-300"}`}>★</button>
            ))}
          </fieldset>
          <Textarea aria-label="Review" maxLength={4000} value={comment} onChange={(e) => setComment(e.target.value)} placeholder="What did you think?" />
          <Button size="sm" loading={submit.isPending}>Submit review</Button>
        </form>
      )}
      {reviews.data?.items.length ? (
        <ul className="space-y-4">
          {reviews.data.items.map((r) => (
            <li key={r.id} className="rounded-xl border border-slate-200 bg-white p-4">
              <div className="flex items-center justify-between"><p className="font-medium">{r.authorName}</p><span className="text-xs text-slate-500">{formatDate(r.createdAt)}</span></div>
              <Rating value={r.rating} />
              {r.comment && <p className="mt-2 text-sm text-slate-700">{r.comment}</p>}
              {r.instructorReply && <p className="mt-3 border-l-2 border-brand-500 pl-3 text-sm text-slate-600"><span className="font-medium">Instructor:</span> {r.instructorReply}</p>}
            </li>
          ))}
        </ul>
      ) : <p className="text-sm text-slate-600">No reviews yet.</p>}
    </section>
  );
}
