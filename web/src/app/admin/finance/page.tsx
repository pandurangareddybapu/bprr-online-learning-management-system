"use client";

import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { formatDate, formatMoney } from "@lms/api-client";
import { useApi } from "@/lib/api";
import { toast } from "@/lib/toast";
import { Badge, Button, Card, Field, Input, Select } from "@/components/ui";

export default function Finance() {
  const api = useApi();
  const qc = useQueryClient();
  const rules = useQuery({ queryKey: ["rules"], queryFn: () => api.admin.commissionRules() });
  const [payoutStatus, setPayoutStatus] = useState("PROCESSING");
  const payouts = useQuery({ queryKey: ["admin-payouts", payoutStatus], queryFn: () => api.admin.payouts(payoutStatus) });
  const promos = useQuery({ queryKey: ["promotions"], queryFn: () => api.admin.promotions() });
  const [rule, setRule] = useState({ scope: "INSTRUCTOR", instructorId: "", courseId: "", platformPercent: "20" });
  const createRule = useMutation({
    mutationFn: () => api.admin.createCommissionRule({ scope: rule.scope as "DEFAULT", instructorId: rule.instructorId || undefined, courseId: rule.courseId || undefined, platformPercent: Number(rule.platformPercent) }),
    onSuccess: () => { toast.success("Rule created"); qc.invalidateQueries({ queryKey: ["rules"] }); }, onError: toast.error,
  });
  const endRule = useMutation({ mutationFn: (id: string) => api.admin.endCommissionRule(id), onSuccess: () => qc.invalidateQueries({ queryKey: ["rules"] }), onError: toast.error });
  const run = useMutation({ mutationFn: () => api.admin.runPayouts(`run-${new Date().toISOString().slice(0, 10)}`), onSuccess: (r) => { toast.success(`${r.length} payouts created`); qc.invalidateQueries({ queryKey: ["admin-payouts"] }); }, onError: toast.error });
  const [promo, setPromo] = useState({ name: "", discountPercent: "20", startsAt: "", endsAt: "" });
  const createPromo = useMutation({
    mutationFn: () => api.admin.createPromotion({ name: promo.name, discountPercent: Number(promo.discountPercent), startsAt: new Date(promo.startsAt).toISOString(), endsAt: new Date(promo.endsAt).toISOString() }),
    onSuccess: () => { toast.success("Promotion scheduled"); qc.invalidateQueries({ queryKey: ["promotions"] }); }, onError: toast.error,
  });
  return (
    <div className="space-y-6">
      <h1 className="text-2xl font-bold">Finance</h1>
      <Card className="space-y-4 p-6">
        <h2 className="text-lg font-semibold">Commission rules</h2>
        <p className="text-sm text-slate-600">Platform share of net (ex-GST) sale value. Most specific active rule wins: course, then instructor, then default.</p>
        <ul className="divide-y divide-slate-100 text-sm">{rules.data?.map((r) => (
          <li key={r.id} className="flex items-center justify-between py-2">
            <span><Badge>{r.scope}</Badge> {r.instructorId && `instructor ${r.instructorId.slice(0, 8)}`} {r.courseId && `course ${r.courseId.slice(0, 8)}`} · <strong>{r.platformPercent}%</strong> · from {formatDate(r.validFrom)}{r.validUntil && ` to ${formatDate(r.validUntil)}`}</span>
            {!r.validUntil && <Button size="sm" variant="ghost" onClick={() => endRule.mutate(r.id)}>End</Button>}
          </li>
        ))}</ul>
        <form className="grid gap-3 md:grid-cols-5" onSubmit={(e) => { e.preventDefault(); createRule.mutate(); }}>
          <Field label="Scope" htmlFor="s"><Select id="s" value={rule.scope} onChange={(e) => setRule({ ...rule, scope: e.target.value })}><option>DEFAULT</option><option>INSTRUCTOR</option><option>COURSE</option></Select></Field>
          <Field label="Instructor user id" htmlFor="i"><Input id="i" value={rule.instructorId} onChange={(e) => setRule({ ...rule, instructorId: e.target.value })} /></Field>
          <Field label="Course id" htmlFor="co"><Input id="co" value={rule.courseId} onChange={(e) => setRule({ ...rule, courseId: e.target.value })} /></Field>
          <Field label="Platform %" htmlFor="p"><Input id="p" type="number" min={0} max={100} step="0.01" value={rule.platformPercent} onChange={(e) => setRule({ ...rule, platformPercent: e.target.value })} /></Field>
          <div className="flex items-end"><Button loading={createRule.isPending}>Add rule</Button></div>
        </form>
      </Card>
      <Card className="space-y-3 p-6">
        <div className="flex items-center justify-between"><h2 className="text-lg font-semibold">Instructor payouts</h2>
          <div className="flex gap-2"><Select aria-label="Payout status" className="w-36" value={payoutStatus} onChange={(e) => setPayoutStatus(e.target.value)}>{["PENDING", "PROCESSING", "PAID", "FAILED"].map((s) => <option key={s}>{s}</option>)}</Select>
            <Button loading={run.isPending} onClick={() => confirm("Create payouts for all eligible instructor balances?") && run.mutate()}>Run payouts</Button></div></div>
        <ul className="divide-y divide-slate-100 text-sm">{payouts.data?.items.map((p) => (
          <li key={p.id} className="flex justify-between py-2"><span>{p.instructorId.slice(0, 8)} · {p.runKey}</span><span>{formatMoney(p.amountMinor)} · {p.status}{p.providerRef && ` · ${p.providerRef}`}</span></li>
        ))}</ul>
      </Card>
      <Card className="space-y-3 p-6">
        <h2 className="text-lg font-semibold">Promotions (site-wide sales)</h2>
        <ul className="text-sm">{promos.data?.map((p) => <li key={p.id}>{p.name} · {p.discountPercent}% · {formatDate(p.startsAt)} to {formatDate(p.endsAt)} {p.active ? "" : "(ended)"}</li>)}</ul>
        <form className="grid gap-3 md:grid-cols-5" onSubmit={(e) => { e.preventDefault(); createPromo.mutate(); }}>
          <Field label="Name" htmlFor="pn"><Input id="pn" required value={promo.name} onChange={(e) => setPromo({ ...promo, name: e.target.value })} /></Field>
          <Field label="Discount %" htmlFor="pd"><Input id="pd" type="number" min={1} max={90} value={promo.discountPercent} onChange={(e) => setPromo({ ...promo, discountPercent: e.target.value })} /></Field>
          <Field label="Starts" htmlFor="ps"><Input id="ps" type="datetime-local" required value={promo.startsAt} onChange={(e) => setPromo({ ...promo, startsAt: e.target.value })} /></Field>
          <Field label="Ends" htmlFor="pe"><Input id="pe" type="datetime-local" required value={promo.endsAt} onChange={(e) => setPromo({ ...promo, endsAt: e.target.value })} /></Field>
          <div className="flex items-end"><Button loading={createPromo.isPending}>Schedule</Button></div>
        </form>
      </Card>
    </div>
  );
}
