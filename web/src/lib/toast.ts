"use client";

import { create } from "zustand";
import { ApiError } from "@lms/api-client";

export interface Toast { id: number; kind: "success" | "error" | "info"; message: string }

export const useToasts = create<{ toasts: Toast[]; push: (kind: Toast["kind"], message: string) => void; dismiss: (id: number) => void }>((set) => ({
  toasts: [],
  push: (kind, message) => {
    const id = Date.now() + Math.random();
    set((s) => ({ toasts: [...s.toasts, { id, kind, message }] }));
    setTimeout(() => set((s) => ({ toasts: s.toasts.filter((t) => t.id !== id) })), 5000);
  },
  dismiss: (id) => set((s) => ({ toasts: s.toasts.filter((t) => t.id !== id) })),
}));

export const toast = {
  success: (m: string) => useToasts.getState().push("success", m),
  info: (m: string) => useToasts.getState().push("info", m),
  error: (e: unknown) => useToasts.getState().push("error", errorMessage(e)),
};

export function errorMessage(e: unknown) {
  if (e instanceof ApiError) {
    const fieldErrors = e.problem.errors ? Object.entries(e.problem.errors).map(([k, v]) => `${k}: ${v}`).join("; ") : "";
    return fieldErrors || e.message;
  }
  return e instanceof Error ? e.message : "Something went wrong";
}
