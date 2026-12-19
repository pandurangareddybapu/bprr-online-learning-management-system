"use client";

import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ApiError, formatDate, formatMoney } from "@lms/api-client";
import { useApi } from "@/lib/api";
import { toast } from "@/lib/toast";
import { Badge, Button, Card, Field, Input, Select, Spinner, Stat } from "@/components/ui";

export default function EarningsPage() {
  const api = useApi();
  const qc = useQueryClient();
  const earnings = useQuery({ queryKey: ["earnings"], queryFn: () => api.studio.earnings() });
  const ledger = useQuery({ queryKey: ["ledger"], queryFn: () => api.studio.ledger() });
  const payouts = useQuery({ queryKey: ["payouts"], queryFn: () => api.studio.payouts() });
  const profile = useQuery({ queryKey: ["instructor-me"], queryFn: () => api.instructor.me().catch((e) => (e instanceof ApiError ? null : Promise.reject(e))) });
  const [method, setMethod] = useState<"UPI" | "BANK">("UPI");
  const [form, setForm] = useState({ upiId: "", accountNumber: "", ifsc: "", accountHolderName: "" });
  const saveAccount = useMutation({
    mutationFn: () => api.instructor.payoutAccount(method === "UPI" ? { method, upiId: form.upiId } : { method, accountNumber: form.accountNumber, ifsc: form.ifsc.toUpperCase(), accountHolderName: form.accountHolderName }),
    onSuccess: () => { toast.success("Payout account saved"); qc.invalidateQueries({ queryKey: ["instructor-me"] }); },
    onError: toast.error,
  });
  if (earnings.isLoading) return <Spinner />;
  const e = earnings.data!;
  return (
    <div className="space-y-6">
      <h1 className="text-2xl font-bold">Earnings &amp; payouts</h1>
      <div className="grid gap-4 md:grid-cols-4">
        <Stat label="Available" value={formatMoney(e.availableMinor)} hint={`Paid out when above ${formatMoney(e.minPayoutMinor)}`} />
        <Stat label="Pending (refund window)" value={formatMoney(e.pendingMinor)} />
        <Stat label="Lifetime earned" value={formatMoney(e.lifetimeEarnedMinor)} />
        <Stat label="Paid out" value={formatMoney(e.paidOutMinor)} />
      </div>
      <Card className="p-6">
        <h2 className="text-lg font-semibold">Payout account</h2>
        {profile.data?.payoutAccountMasked && <p className="mt-1 text-sm">Current: {profile.data.payoutMethod} {profile.data.payoutAccountMasked}</p>}
        <p className="mt-1 text-xs text-slate-500">Details are tokenised with our payout partner; we only keep a masked reference.</p>
        <form className="mt-4 grid gap-3 md:grid-cols-2" onSubmit={(ev) => { ev.preventDefault(); saveAccount.mutate(); }}>
          <Field label="Method" htmlFor="m"><Select id="m" value={method} onChange={(ev) => setMethod(ev.target.value as "UPI" | "BANK")}><option value="UPI">UPI</option><option value="BANK">Bank account</option></Select></Field>
          {method === "UPI" ? <Field label="UPI ID" htmlFor="u"><Input id="u" required placeholder="name@bank" value={form.upiId} onChange={(ev) => setForm({ ...form, upiId: ev.target.value })} /></Field> : (
            <>
              <Field label="Account holder name" htmlFor="ah"><Input id="ah" required value={form.accountHolderName} onChange={(ev) => setForm({ ...form, accountHolderName: ev.target.value })} /></Field>
              <Field label="Account number" htmlFor="an"><Input id="an" required inputMode="numeric" autoComplete="off" value={form.accountNumber} onChange={(ev) => setForm({ ...form, accountNumber: ev.target.value })} /></Field>
              <Field label="IFSC" htmlFor="ifsc"><Input id="ifsc" required value={form.ifsc} onChange={(ev) => setForm({ ...form, ifsc: ev.target.value })} /></Field>
            </>
          )}
          <div className="md:col-span-2"><Button loading={saveAccount.isPending}>Save payout account</Button></div>
        </form>
      </Card>
      <Card className="overflow-x-auto p-0">
        <h2 className="p-4 text-lg font-semibold">Ledger</h2>
        <table className="w-full text-sm">
          <thead className="bg-slate-50 text-left"><tr><th className="p-3">Date</th><th className="p-3">Description</th><th className="p-3 text-right">Gross</th><th className="p-3 text-right">Platform fee</th><th className="p-3 text-right">Amount</th><th className="p-3">Available</th></tr></thead>
          <tbody>{ledger.data?.items.map((l) => (
            <tr key={l.id} className="border-t border-slate-100">
              <td className="p-3">{formatDate(l.createdAt)}</td><td className="p-3">{l.description}</td>
              <td className="p-3 text-right">{l.grossMinor ? formatMoney(l.grossMinor) : "-"}</td><td className="p-3 text-right">{l.platformFeeMinor ? formatMoney(l.platformFeeMinor) : "-"}</td>
              <td className={`p-3 text-right font-medium ${l.amountMinor < 0 ? "text-red-700" : "text-emerald-700"}`}>{formatMoney(l.amountMinor)}</td><td className="p-3">{formatDate(l.availableAt)}</td>
            </tr>
          ))}</tbody>
        </table>
      </Card>
      <Card className="p-4">
        <h2 className="mb-2 text-lg font-semibold">Payouts</h2>
        {!payouts.data?.items.length ? <p className="text-sm text-slate-600">No payouts yet.</p> : (
          <ul className="space-y-1 text-sm">{payouts.data.items.map((p) => <li key={p.id}>{formatDate(p.createdAt)} · {formatMoney(p.amountMinor)} · <Badge tone={p.status === "PAID" ? "success" : p.status === "FAILED" ? "danger" : "warning"}>{p.status}</Badge>{p.failureReason && ` · ${p.failureReason}`}</li>)}</ul>
        )}
      </Card>
    </div>
  );
}
