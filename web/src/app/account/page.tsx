"use client";

import Link from "next/link";
import { useEffect } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useApi, useMe } from "@/lib/api";
import { useAuth } from "@/lib/auth";
import { toast } from "@/lib/toast";
import { RequireAuth } from "@/components/RequireAuth";
import { Button, Card, Field, Input } from "@/components/ui";

const schema = z.object({
  displayName: z.string().trim().min(1, "Required").max(150),
  headline: z.string().max(200).optional(),
  phone: z.string().regex(/^\+?[0-9]{8,15}$/, "Use international format, e.g. +919812345678").or(z.literal("")).optional(),
  timeZone: z.string().max(64),
  marketingConsent: z.boolean(),
});
type Form = z.infer<typeof schema>;

function Account() {
  const api = useApi();
  const qc = useQueryClient();
  const { me } = useMe();
  const { logout } = useAuth();
  const form = useForm<Form>({ resolver: zodResolver(schema) });
  useEffect(() => { if (me) form.reset({ displayName: me.displayName, headline: me.headline ?? "", phone: me.phone ?? "", timeZone: me.timeZone, marketingConsent: me.marketingConsent }); }, [me, form]);
  const save = useMutation({
    mutationFn: (v: Form) => api.me.update({ ...v, phone: v.phone || undefined }),
    onSuccess: () => { toast.success("Profile saved"); qc.invalidateQueries({ queryKey: ["me"] }); },
    onError: toast.error,
  });
  const prefs = useQuery({ queryKey: ["prefs"], queryFn: () => api.raw.get<{ emailEnabled: boolean; pushEnabled: boolean; smsEnabled: boolean; remindersEnabled: boolean }>("/api/v1/me/notification-preferences") });
  const savePrefs = useMutation({ mutationFn: (p: NonNullable<typeof prefs.data>) => api.raw.put("/api/v1/me/notification-preferences", p), onSuccess: () => { toast.success("Preferences saved"); prefs.refetch(); } });
  const del = useMutation({ mutationFn: () => api.me.delete(), onSuccess: () => logout(), onError: toast.error });
  const e = form.formState.errors;
  return (
    <div className="space-y-6">
      <nav className="flex gap-4 text-sm"><Link href="/account/orders" className="underline">Purchase history</Link><Link href="/account/subscription" className="underline">Subscription</Link><Link href="/certificates" className="underline">Certificates</Link></nav>
      <Card className="p-6">
        <h2 className="mb-4 text-lg font-semibold">Profile</h2>
        <form className="grid gap-4 md:grid-cols-2" onSubmit={form.handleSubmit((v) => save.mutate(v))} noValidate>
          <Field label="Display name" error={e.displayName?.message} htmlFor="dn"><Input id="dn" aria-invalid={!!e.displayName} {...form.register("displayName")} /></Field>
          <Field label="Headline" error={e.headline?.message} htmlFor="hl"><Input id="hl" {...form.register("headline")} /></Field>
          <Field label="Mobile number" error={e.phone?.message} htmlFor="ph" hint="Used for important account notifications only"><Input id="ph" aria-invalid={!!e.phone} {...form.register("phone")} /></Field>
          <Field label="Time zone" htmlFor="tz"><Input id="tz" {...form.register("timeZone")} /></Field>
          <label className="flex items-center gap-2 text-sm md:col-span-2"><input type="checkbox" {...form.register("marketingConsent")} /> Send me course recommendations and offers</label>
          <div className="md:col-span-2"><Button loading={save.isPending}>Save changes</Button></div>
        </form>
        <p className="mt-4 text-xs text-slate-500">Email and password are managed by your sign-in provider ({me?.email}). Enable two-factor authentication from the sign-in account page.</p>
      </Card>
      {prefs.data && (
        <Card className="p-6">
          <h2 className="mb-4 text-lg font-semibold">Notifications</h2>
          {(["emailEnabled", "pushEnabled", "remindersEnabled"] as const).map((k) => (
            <label key={k} className="flex items-center gap-2 py-1 text-sm">
              <input type="checkbox" checked={prefs.data[k]} onChange={(ev) => savePrefs.mutate({ ...prefs.data!, [k]: ev.target.checked })} />
              {{ emailEnabled: "Email notifications", pushEnabled: "Mobile push notifications", remindersEnabled: "Learning reminders" }[k]}
            </label>
          ))}
        </Card>
      )}
      <Card className="border-red-200 p-6">
        <h2 className="text-lg font-semibold text-red-700">Delete account</h2>
        <p className="mt-1 text-sm text-slate-600">Your personal data is erased. Invoices are retained in anonymised form as required by tax law. This cannot be undone.</p>
        <Button variant="danger" className="mt-4" loading={del.isPending} onClick={() => confirm("Permanently delete your account?") && del.mutate()}>Delete my account</Button>
      </Card>
    </div>
  );
}

export default function AccountPage() {
  return <RequireAuth><div className="mx-auto max-w-4xl px-4 py-8"><h1 className="mb-6 text-2xl font-bold">Account settings</h1><Account /></div></RequireAuth>;
}
