"use client";

import Link from "next/link";
import { useQuery } from "@tanstack/react-query";
import { formatDate, formatMoney } from "@lms/api-client";
import { useApi } from "@/lib/api";
import { RequireAuth } from "@/components/RequireAuth";
import { Badge, EmptyState, Spinner } from "@/components/ui";

function Orders() {
  const api = useApi();
  const q = useQuery({ queryKey: ["orders"], queryFn: () => api.me.orders() });
  if (q.isLoading) return <Spinner />;
  if (!q.data?.items.length) return <EmptyState title="No purchases yet" />;
  return (
    <div className="overflow-x-auto rounded-xl border border-slate-200 bg-white">
      <table className="w-full text-sm">
        <thead className="bg-slate-50 text-left"><tr><th className="p-3">Order</th><th className="p-3">Date</th><th className="p-3">Items</th><th className="p-3">Total</th><th className="p-3">Status</th></tr></thead>
        <tbody>{q.data.items.map((o) => (
          <tr key={o.id} className="border-t border-slate-100">
            <td className="p-3"><Link className="text-brand-700 underline" href={`/account/orders/${o.id}`}>{o.orderNumber}</Link></td>
            <td className="p-3">{formatDate(o.createdAt)}</td><td className="p-3">{o.items.length}</td><td className="p-3">{formatMoney(o.totalMinor)}</td>
            <td className="p-3"><Badge tone={o.status === "PAID" ? "success" : o.status.includes("REFUND") ? "warning" : o.status === "FAILED" ? "danger" : "neutral"}>{o.status.replace("_", " ").toLowerCase()}</Badge></td>
          </tr>
        ))}</tbody>
      </table>
    </div>
  );
}

export default function OrdersPage() {
  return <RequireAuth><div className="mx-auto max-w-5xl px-4 py-8"><h1 className="mb-6 text-2xl font-bold">Purchase history</h1><Orders /></div></RequireAuth>;
}
