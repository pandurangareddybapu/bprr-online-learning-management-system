"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { formatMoney, newIdempotencyKey } from "@lms/api-client";
import { useApi, useMe } from "@/lib/api";
import { toast } from "@/lib/toast";
import { RequireAuth } from "@/components/RequireAuth";
import { usePayment } from "@/components/PaymentDialog";
import { Button, Card, EmptyState, Input, Spinner, buttonVariants } from "@/components/ui";

function Cart() {
  const api = useApi();
  const qc = useQueryClient();
  const router = useRouter();
  const { me } = useMe();
  const [coupon, setCoupon] = useState("");
  const [applied, setApplied] = useState<string | undefined>();
  const [key, setKey] = useState(newIdempotencyKey);
  const cart = useQuery({ queryKey: ["cart", applied], queryFn: () => api.commerce.cart(applied) });
  const { pay, dialog } = usePayment();
  const remove = useMutation({ mutationFn: (id: string) => api.commerce.removeFromCart(id), onSuccess: () => qc.invalidateQueries({ queryKey: ["cart"] }) });
  const checkout = useMutation({
    mutationFn: async () => {
      const r = await api.commerce.checkout({ fromCart: true, couponCode: applied }, key);
      if (r.order.status === "PAID") return r.order.id;
      const ok = await pay(r.payment!, `Order ${r.order.orderNumber}`, { email: me?.email, name: me?.displayName });
      if (!ok) { setKey(newIdempotencyKey()); return null; }
      return r.order.id;
    },
    onSuccess: (orderId) => {
      if (!orderId) return;
      qc.invalidateQueries({ queryKey: ["cart"] });
      toast.success("Payment successful");
      router.push(`/account/orders/${orderId}`);
    },
    onError: toast.error,
  });
  if (cart.isLoading) return <Spinner />;
  const q = cart.data?.quote;
  if (!q || !q.lines.length) return <EmptyState title="Your cart is empty" action={<Link href="/courses" className={buttonVariants()}>Keep shopping</Link>} />;
  return (
    <div className="grid gap-8 lg:grid-cols-[1fr_340px]">
      <ul className="space-y-3">
        {q.lines.map((l) => (
          <li key={l.courseId + (l.bundleId ?? "")} className="flex items-center justify-between rounded-xl border border-slate-200 bg-white p-4">
            <div><p className="font-medium">{l.title}</p>{l.promotion && <p className="text-xs text-emerald-700">{l.promotion}</p>}</div>
            <div className="text-right">
              <p className="font-semibold">{formatMoney(l.finalPriceMinor)}</p>
              {l.discountMinor > 0 && <p className="text-xs text-slate-500 line-through">{formatMoney(l.listPriceMinor)}</p>}
              <button className="text-xs text-red-600" onClick={() => remove.mutate(l.bundleId ?? l.courseId)}>Remove</button>
            </div>
          </li>
        ))}
      </ul>
      <Card className="h-fit space-y-3 p-5">
        <div className="flex justify-between text-sm"><span>Subtotal</span><span>{formatMoney(q.subtotalMinor)}</span></div>
        {q.discountMinor > 0 && <div className="flex justify-between text-sm text-emerald-700"><span>Discounts</span><span>-{formatMoney(q.discountMinor)}</span></div>}
        <div className="flex justify-between text-lg font-bold"><span>Total</span><span>{formatMoney(q.totalMinor)}</span></div>
        <p className="text-xs text-slate-500">Includes GST of {formatMoney(q.taxMinor)}</p>
        <form className="flex gap-2" onSubmit={(e) => { e.preventDefault(); setApplied(coupon.trim() || undefined); }}>
          <Input aria-label="Coupon code" placeholder="Coupon code" value={coupon} onChange={(e) => setCoupon(e.target.value.toUpperCase())} />
          <Button variant="secondary">Apply</Button>
        </form>
        {q.couponError && <p role="alert" className="text-xs text-red-600">{q.couponError}</p>}
        {q.couponCode && <p className="text-xs text-emerald-700">Coupon {q.couponCode} applied</p>}
        <Button className="w-full" size="lg" loading={checkout.isPending} onClick={() => checkout.mutate()}>Checkout</Button>
        <p className="text-xs text-slate-500">Payments are processed securely by our payment partner. We never see your card details.</p>
      </Card>
      {dialog}
    </div>
  );
}

export default function CartPage() {
  return <RequireAuth><div className="mx-auto max-w-6xl px-4 py-8"><h1 className="mb-6 text-2xl font-bold">Shopping cart</h1><Cart /></div></RequireAuth>;
}
