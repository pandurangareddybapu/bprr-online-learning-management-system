"use client";

import { useParams } from "next/navigation";
import { useState } from "react";
import { useMutation, useQuery } from "@tanstack/react-query";
import { formatDate, formatMoney } from "@lms/api-client";
import { useApi } from "@/lib/api";
import { toast } from "@/lib/toast";
import { RequireAuth } from "@/components/RequireAuth";
import { Badge, Button, Card, Field, Spinner, Textarea } from "@/components/ui";

function OrderDetail() {
  const { id } = useParams<{ id: string }>();
  const api = useApi();
  const order = useQuery({ queryKey: ["order", id], queryFn: () => api.me.order(id), refetchInterval: (q) => (q.state.data?.status === "PENDING_PAYMENT" ? 3000 : false) });
  const [reason, setReason] = useState("");
  const [selected, setSelected] = useState<string[]>([]);
  const refund = useMutation({
    mutationFn: () => api.me.requestRefund(id, reason, selected.length ? selected : undefined),
    onSuccess: (r) => { toast.success(r.status === "REQUESTED" ? "Refund requested - our team will review it" : "Refund approved"); setReason(""); order.refetch(); },
    onError: toast.error,
  });
  if (order.isLoading) return <Spinner />;
  const o = order.data!;
  const refundable = (o.status === "PAID" || o.status === "PARTIALLY_REFUNDED") && o.items.some((i) => !i.refunded && i.finalPriceMinor > 0);
  return (
    <div className="space-y-6 print:space-y-2">
      <Card className="p-6">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div><h1 className="text-xl font-bold">Order {o.orderNumber}</h1><p className="text-sm text-slate-500">{formatDate(o.createdAt)}{o.paidAt && ` · paid ${formatDate(o.paidAt)}`}</p></div>
          <Badge tone={o.status === "PAID" ? "success" : "neutral"}>{o.status}</Badge>
        </div>
        <table className="mt-4 w-full text-sm">
          <tbody>{o.items.map((i) => (
            <tr key={i.id} className="border-t border-slate-100">
              {refundable && <td className="w-8 py-2"><input type="checkbox" aria-label={`Select ${i.title} for refund`} disabled={i.refunded}
                                                         checked={selected.includes(i.id)} onChange={(e) => setSelected(e.target.checked ? [...selected, i.id] : selected.filter((x) => x !== i.id))} /></td>}
              <td className="py-2">{i.title}{i.refunded && <Badge tone="warning" className="ml-2">refunded</Badge>}</td>
              <td className="py-2 text-right">{formatMoney(i.finalPriceMinor)}</td>
            </tr>
          ))}</tbody>
        </table>
        <dl className="mt-4 space-y-1 border-t border-slate-200 pt-3 text-sm">
          <div className="flex justify-between"><dt>Subtotal</dt><dd>{formatMoney(o.subtotalMinor)}</dd></div>
          {o.discountMinor > 0 && <div className="flex justify-between"><dt>Discount{o.couponCode && ` (${o.couponCode})`}</dt><dd>-{formatMoney(o.discountMinor)}</dd></div>}
          <div className="flex justify-between font-semibold"><dt>Total (incl. GST {formatMoney(o.taxMinor)})</dt><dd>{formatMoney(o.totalMinor)}</dd></div>
          {o.refundedMinor > 0 && <div className="flex justify-between text-amber-700"><dt>Refunded</dt><dd>{formatMoney(o.refundedMinor)}</dd></div>}
        </dl>
        <Button variant="secondary" size="sm" className="mt-4 print:hidden" onClick={() => window.print()}>Print receipt</Button>
      </Card>
      {o.refunds.length > 0 && (
        <Card className="p-6"><h2 className="mb-2 font-semibold">Refunds</h2>
          <ul className="space-y-1 text-sm">{o.refunds.map((r) => <li key={r.id}>{formatMoney(r.amountMinor)} · {r.status.toLowerCase()} · {formatDate(r.createdAt)}{r.note && ` · ${r.note}`}</li>)}</ul></Card>
      )}
      {refundable && (
        <Card className="p-6 print:hidden">
          <h2 className="font-semibold">Request a refund</h2>
          <p className="mt-1 text-sm text-slate-600">Refunds within 30 days for courses less than 30% complete are approved automatically. Others are reviewed by our team.</p>
          <form className="mt-3 space-y-3" onSubmit={(e) => { e.preventDefault(); refund.mutate(); }}>
            <Field label="Reason" htmlFor="reason"><Textarea id="reason" required minLength={5} maxLength={500} value={reason} onChange={(e) => setReason(e.target.value)} /></Field>
            <Button variant="secondary" loading={refund.isPending}>{selected.length ? `Refund ${selected.length} item(s)` : "Refund all eligible items"}</Button>
          </form>
        </Card>
      )}
    </div>
  );
}

export default function OrderPage() {
  return <RequireAuth><div className="mx-auto max-w-3xl px-4 py-8"><OrderDetail /></div></RequireAuth>;
}
