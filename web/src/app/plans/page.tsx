"use client";

import { useRouter } from "next/navigation";
import { useMutation, useQuery } from "@tanstack/react-query";
import { formatDate, formatMoney, type Plan } from "@lms/api-client";
import { useAuth } from "@/lib/auth";
import { useApi, useMe } from "@/lib/api";
import { toast } from "@/lib/toast";
import { usePayment } from "@/components/PaymentDialog";
import { Badge, Button, Card, Spinner } from "@/components/ui";

export default function PlansPage() {
  const api = useApi();
  const router = useRouter();
  const { user, login } = useAuth();
  const { me } = useMe();
  const plans = useQuery({ queryKey: ["plans"], queryFn: () => api.catalog.plans() });
  const sub = useQuery({ queryKey: ["subscription"], queryFn: () => api.commerce.subscription(), enabled: !!user });
  const { pay, dialog } = usePayment();
  const live = sub.data && ["ACTIVE", "PAST_DUE"].includes(sub.data.status) ? sub.data : null;
  const subscribe = useMutation({
    mutationFn: async (plan: Plan) => {
      const r = live ? await api.commerce.changePlan(plan.code) : await api.commerce.subscribe(plan.code);
      if (!r.checkout) return "scheduled";
      return (await pay(r.checkout, `${plan.name} subscription`, { email: me?.email, name: me?.displayName })) ? "paid" : "cancelled";
    },
    onSuccess: (r) => {
      if (r === "scheduled") toast.info("Your plan will change at the next renewal");
      if (r === "paid") { toast.success("Welcome to Plus!"); router.push("/account/subscription"); }
    },
    onError: toast.error,
  });
  return (
    <div className="mx-auto max-w-5xl px-4 py-12">
      <h1 className="text-center text-3xl font-bold">Unlimited learning with Plus</h1>
      <p className="mx-auto mt-2 max-w-2xl text-center text-slate-600">Get access to every Plus-eligible course. Cancel anytime; access continues until the end of your billing period.</p>
      {live && <p className="mt-4 text-center text-sm">Current plan: <strong>{live.planName}</strong> until {formatDate(live.currentPeriodEnd)}</p>}
      {plans.isLoading ? <Spinner /> : (
        <div className="mt-10 grid gap-6 md:grid-cols-2">
          {plans.data?.map((p) => (
            <Card key={p.id} className="flex flex-col p-6">
              <div className="flex items-center justify-between"><h2 className="text-xl font-bold">{p.name}</h2>{p.billingPeriod === "ANNUAL" && <Badge tone="success">Best value</Badge>}</div>
              <p className="mt-2 text-sm text-slate-600">{p.description}</p>
              <p className="mt-6 text-4xl font-bold">{formatMoney(p.priceMinor, p.currency)}<span className="text-base font-normal text-slate-500">/{p.billingPeriod === "ANNUAL" ? "year" : "month"}</span></p>
              <p className="text-xs text-slate-500">Inclusive of GST. Prepaid; renew anytime.</p>
              <Button className="mt-6" size="lg" disabled={live?.planCode === p.code} loading={subscribe.isPending && subscribe.variables?.id === p.id}
                      onClick={() => (user ? subscribe.mutate(p) : login())}>
                {live?.planCode === p.code ? "Current plan" : live ? "Switch to this plan" : "Subscribe"}
              </Button>
            </Card>
          ))}
        </div>
      )}
      {dialog}
    </div>
  );
}
