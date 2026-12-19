"use client";

import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { formatDate, formatMoney } from "@lms/api-client";
import { useApi } from "@/lib/api";
import { toast } from "@/lib/toast";
import { Badge, Button, Card, Field, Input, Select } from "@/components/ui";

export default function CouponsPage() {
  const api = useApi();
  const qc = useQueryClient();
  const coupons = useQuery({ queryKey: ["coupons"], queryFn: () => api.studio.coupons() });
  const courses = useQuery({ queryKey: ["studio-courses"], queryFn: () => api.studio.courses() });
  const [f, setF] = useState({ code: "", discountType: "PERCENT" as "PERCENT" | "FIXED", value: "20", courseId: "", maxRedemptions: "" });
  const create = useMutation({
    mutationFn: () => api.studio.createCoupon({ code: f.code, discountType: f.discountType, discountValue: f.discountType === "PERCENT" ? Number(f.value) : Math.round(Number(f.value) * 100),
      courseId: f.courseId || undefined, maxRedemptions: f.maxRedemptions ? Number(f.maxRedemptions) : undefined }),
    onSuccess: () => { toast.success("Coupon created"); qc.invalidateQueries({ queryKey: ["coupons"] }); },
    onError: toast.error,
  });
  return (
    <div className="space-y-6">
      <h1 className="text-2xl font-bold">Coupons</h1>
      <Card className="p-6">
        <form className="grid gap-3 md:grid-cols-5" onSubmit={(e) => { e.preventDefault(); create.mutate(); }}>
          <Field label="Code" htmlFor="c"><Input id="c" required pattern="[A-Za-z0-9_-]{3,40}" value={f.code} onChange={(e) => setF({ ...f, code: e.target.value.toUpperCase() })} /></Field>
          <Field label="Type" htmlFor="t"><Select id="t" value={f.discountType} onChange={(e) => setF({ ...f, discountType: e.target.value as "PERCENT" | "FIXED" })}><option value="PERCENT">Percent</option><option value="FIXED">Fixed (INR)</option></Select></Field>
          <Field label="Value" htmlFor="v"><Input id="v" type="number" min={1} required value={f.value} onChange={(e) => setF({ ...f, value: e.target.value })} /></Field>
          <Field label="Course" htmlFor="co"><Select id="co" value={f.courseId} onChange={(e) => setF({ ...f, courseId: e.target.value })}><option value="">All my courses</option>{courses.data?.items.map((c) => <option key={c.id} value={c.id}>{c.title}</option>)}</Select></Field>
          <Field label="Max uses" htmlFor="mx"><Input id="mx" type="number" min={1} value={f.maxRedemptions} onChange={(e) => setF({ ...f, maxRedemptions: e.target.value })} /></Field>
          <div className="md:col-span-5"><Button loading={create.isPending}>Create coupon</Button></div>
        </form>
      </Card>
      <Card className="p-4"><ul className="divide-y divide-slate-100 text-sm">{coupons.data?.map((c) => (
        <li key={c.id} className="flex justify-between py-2"><span className="font-mono">{c.code}</span><span>{c.discountType === "PERCENT" ? `${c.discountValue}%` : formatMoney(c.discountValue)} off · used {c.redemptionsCount}{c.maxRedemptions ? `/${c.maxRedemptions}` : ""}{c.validUntil && ` · until ${formatDate(c.validUntil)}`}</span><Badge tone={c.active ? "success" : "neutral"}>{c.active ? "active" : "inactive"}</Badge></li>
      ))}</ul></Card>
    </div>
  );
}
