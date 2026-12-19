"use client";

import Link from "next/link";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { formatDate, formatMoney } from "@lms/api-client";
import { useApi, useMe } from "@/lib/api";
import { toast } from "@/lib/toast";
import { RequireAuth } from "@/components/RequireAuth";
import { usePayment } from "@/components/PaymentDialog";
import { Badge, Button, Card, EmptyState, Spinner, buttonVariants } from "@/components/ui";

function Subscription() {
  const api = useApi();
  const qc = useQueryClient();
  const { me } = useMe();
  const sub = useQuery({ queryKey: ["subscription"], queryFn: () => api.commerce.subscription() });
  const { pay, dialog } = usePayment();
  const refresh = () => qc.invalidateQueries({ queryKey: ["subscription"] });
  const renew = useMutation({
    mutationFn: async () => { const r = await api.commerce.renew(); return r.checkout ? pay(r.checkout, "Plus renewal", { email: me?.email }) : true; },
    onSuccess: (ok) => { if (ok) { toast.success("Renewed"); setTimeout(refresh, 1500); } }, onError: toast.error,
  });
  const cancel = useMutation({ mutationFn: () => api.commerce.cancel(), onSuccess: refresh, onError: toast.error });
  const resume = useMutation({ mutationFn: () => api.commerce.resume(), onSuccess: refresh, onError: toast.error });
  if (sub.isLoading) return <Spinner />;
  const s = sub.data;
  if (!s) return <EmptyState title="No active subscription" action={<Link className={buttonVariants()} href="/plans">See plans</Link>} />;
  return (
    <Card className="space-y-3 p-6">
      <div className="flex items-center justify-between"><h2 className="text-xl font-bold">{s.planName}</h2><Badge tone={s.status === "ACTIVE" ? "success" : "warning"}>{s.status.replace("_", " ")}</Badge></div>
      <p className="text-sm">{formatMoney(s.priceMinor)} / {s.billingPeriod === "ANNUAL" ? "year" : "month"}</p>
      {s.currentPeriodEnd && <p className="text-sm text-slate-600">{s.cancelAtPeriodEnd ? "Access ends" : "Current period ends"} on {formatDate(s.currentPeriodEnd)}</p>}
      {s.status === "PAST_DUE" && <p className="text-sm text-amber-700">Payment due. Renew before {formatDate(s.graceUntil)} to keep access.</p>}
      {s.pendingPlanCode && <p className="text-sm text-slate-600">Switching to {s.pendingPlanCode} at renewal.</p>}
      {s.status === "PENDING_PAYMENT" && <p className="text-sm text-amber-700">Awaiting payment for this subscription.</p>}
      <div className="flex flex-wrap gap-2 pt-2">
        {(s.status === "ACTIVE" || s.status === "PAST_DUE") && <Button loading={renew.isPending} onClick={() => renew.mutate()}>Renew now</Button>}
        <Link className={buttonVariants({ variant: "secondary" })} href="/plans">Change plan</Link>
        {s.cancelAtPeriodEnd ? <Button variant="secondary" loading={resume.isPending} onClick={() => resume.mutate()}>Resume subscription</Button>
          : <Button variant="ghost" loading={cancel.isPending} onClick={() => cancel.mutate()}>Cancel subscription</Button>}
      </div>
      {dialog}
    </Card>
  );
}

export default function SubscriptionPage() {
  return <RequireAuth><div className="mx-auto max-w-3xl px-4 py-8"><h1 className="mb-6 text-2xl font-bold">Subscription</h1><Subscription /></div></RequireAuth>;
}
