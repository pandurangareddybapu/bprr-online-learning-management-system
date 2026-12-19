"use client";

import { useState } from "react";
import { formatMoney, type CheckoutSession } from "@lms/api-client";
import { useApi } from "@/lib/api";
import { toast } from "@/lib/toast";
import { Button, Modal } from "./ui";

declare global {
  interface Window { Razorpay?: new (options: Record<string, unknown>) => { open: () => void; on: (ev: string, cb: (r: any) => void) => void } }
}

function loadRazorpay(): Promise<void> {
  return new Promise((resolve, reject) => {
    if (window.Razorpay) return resolve();
    const s = document.createElement("script");
    s.src = "https://checkout.razorpay.com/v1/checkout.js";
    s.onload = () => resolve();
    s.onerror = () => reject(new Error("Could not load payment provider"));
    document.body.appendChild(s);
  });
}

/**
 * Hosted, tokenized payment collection: card/UPI/netbanking data goes straight to the provider; we only receive the
 * payment id + signature, which the API verifies. The sandbox provider shows a simulated checkout for development.
 */
export function usePayment() {
  const api = useApi();
  const [sandbox, setSandbox] = useState<{ session: CheckoutSession; resolve: (ok: boolean) => void } | null>(null);
  const [busy, setBusy] = useState(false);

  async function pay(session: CheckoutSession, description: string, prefill?: { email?: string; name?: string }): Promise<boolean> {
    if (session.provider === "sandbox") return new Promise((resolve) => setSandbox({ session, resolve }));
    await loadRazorpay();
    return new Promise((resolve) => {
      const rzp = new window.Razorpay!({
        key: session.publicKey, order_id: session.providerOrderId, amount: session.amountMinor, currency: session.currency,
        name: "Vidyalaya", description, prefill, theme: { color: "#2453e0" },
        handler: async (r: { razorpay_payment_id: string; razorpay_signature: string }) => {
          try {
            await api.commerce.confirmPayment(session.paymentId, r.razorpay_payment_id, r.razorpay_signature);
            resolve(true);
          } catch (e) {
            toast.error(e);
            resolve(false);
          }
        },
        modal: { ondismiss: () => resolve(false) },
      });
      rzp.on("payment.failed", (r) => toast.error(new Error(r?.error?.description ?? "Payment failed")));
      rzp.open();
    });
  }

  async function sandboxComplete(success: boolean) {
    if (!sandbox) return;
    setBusy(true);
    try {
      const r = await api.commerce.simulateSandboxPayment(sandbox.session.paymentId, success);
      if (success && r.signature) await api.commerce.confirmPayment(sandbox.session.paymentId, r.providerPaymentId, r.signature);
      else toast.error(new Error("Payment declined (sandbox)"));
      sandbox.resolve(success);
    } catch (e) {
      toast.error(e);
      sandbox.resolve(false);
    } finally {
      setBusy(false);
      setSandbox(null);
    }
  }

  const dialog = (
    <Modal open={!!sandbox} onClose={() => { sandbox?.resolve(false); setSandbox(null); }} title="Sandbox checkout">
      <p className="text-sm text-slate-600">Development payment provider. No real money is moved.</p>
      <p className="my-4 text-2xl font-bold">{sandbox && formatMoney(sandbox.session.amountMinor, sandbox.session.currency)}</p>
      <div className="flex gap-2">
        <Button loading={busy} onClick={() => sandboxComplete(true)}>Pay successfully</Button>
        <Button variant="secondary" disabled={busy} onClick={() => sandboxComplete(false)}>Simulate failure</Button>
      </div>
    </Modal>
  );
  return { pay, dialog };
}
