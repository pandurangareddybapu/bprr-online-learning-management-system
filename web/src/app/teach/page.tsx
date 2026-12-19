"use client";

import Link from "next/link";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ApiError } from "@lms/api-client";
import { useAuth } from "@/lib/auth";
import { useApi } from "@/lib/api";
import { toast } from "@/lib/toast";
import { Badge, Button, Card, Field, Input, Textarea, buttonVariants } from "@/components/ui";

const schema = z.object({
  displayName: z.string().trim().min(2).max(150),
  headline: z.string().trim().min(5, "Tell learners what you do").max(200),
  bio: z.string().trim().min(50, "Please write at least 50 characters").max(5000),
  expertise: z.string().trim().min(2, "List at least one area"),
  websiteUrl: z.url("Must be a valid https URL").startsWith("https://", "Must be https").or(z.literal("")),
});
type Form = z.infer<typeof schema>;

export default function TeachPage() {
  const { user, login } = useAuth();
  const api = useApi();
  const qc = useQueryClient();
  const profile = useQuery({ queryKey: ["instructor-me"], enabled: !!user, retry: false,
    queryFn: () => api.instructor.me().catch((e) => (e instanceof ApiError && e.status === 404 ? null : Promise.reject(e))) });
  const form = useForm<Form>({ resolver: zodResolver(schema), defaultValues: { websiteUrl: "" } });
  const apply = useMutation({
    mutationFn: (v: Form) => api.instructor.apply({ ...v, websiteUrl: v.websiteUrl || undefined, expertise: v.expertise.split(",").map((s) => s.trim()).filter(Boolean) }),
    onSuccess: () => { toast.success("Application submitted"); qc.invalidateQueries({ queryKey: ["instructor-me"] }); },
    onError: toast.error,
  });
  const e = form.formState.errors;
  const p = profile.data;
  return (
    <div className="mx-auto max-w-3xl px-4 py-12">
      <h1 className="text-3xl font-bold">Teach what you know</h1>
      <p className="mt-2 text-slate-600">Publish video courses, reach learners everywhere and earn from every sale (70% of net revenue by default) plus a share of Plus subscription revenue based on watch time.</p>
      {!user ? <Button className="mt-8" size="lg" onClick={() => login()}>Sign in to apply</Button>
        : p && p.status !== "REJECTED" ? (
          <Card className="mt-8 p-6">
            <p>Application status: <Badge tone={p.status === "APPROVED" ? "success" : "warning"}>{p.status}</Badge></p>
            {p.status === "APPROVED" ? <Link className={buttonVariants({ className: "mt-4" })} href="/studio">Open the studio</Link>
              : <p className="mt-2 text-sm text-slate-600">Our team reviews applications within 2 business days. You&apos;ll get an email when it&apos;s decided.</p>}
          </Card>
        ) : (
          <Card className="mt-8 p-6">
            {p?.status === "REJECTED" && <p className="mb-4 rounded bg-amber-50 p-3 text-sm text-amber-800">Previous application not approved: {p.rejectionReason}. You can update and resubmit.</p>}
            <form className="space-y-4" onSubmit={form.handleSubmit((v) => apply.mutate(v))} noValidate>
              <Field label="Public name" error={e.displayName?.message} htmlFor="n"><Input id="n" {...form.register("displayName")} /></Field>
              <Field label="Headline" error={e.headline?.message} htmlFor="h" hint="e.g. Senior Data Engineer at a fintech"><Input id="h" {...form.register("headline")} /></Field>
              <Field label="About you" error={e.bio?.message} htmlFor="b"><Textarea id="b" rows={6} {...form.register("bio")} /></Field>
              <Field label="Areas of expertise" error={e.expertise?.message} htmlFor="x" hint="Comma separated"><Input id="x" {...form.register("expertise")} /></Field>
              <Field label="Website or LinkedIn" error={e.websiteUrl?.message} htmlFor="w"><Input id="w" {...form.register("websiteUrl")} /></Field>
              <Button loading={apply.isPending}>Submit application</Button>
            </form>
          </Card>
        )}
    </div>
  );
}
