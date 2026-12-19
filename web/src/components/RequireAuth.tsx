"use client";

import { useEffect, type ReactNode } from "react";
import { useAuth } from "@/lib/auth";
import { useMe } from "@/lib/api";
import { EmptyState, Spinner, Button } from "./ui";
import Link from "next/link";

/** Client-side gate for UX only; every API call is authorised server-side. */
export function RequireAuth({ children, role }: { children: ReactNode; role?: "INSTRUCTOR" | "ADMIN" }) {
  const { user, ready, login } = useAuth();
  const me = useMe();
  useEffect(() => {
    if (ready && !user) void login();
  }, [ready, user, login]);
  if (!ready || !user || me.isLoading) return <Spinner />;
  if (role && !me.me?.roles.includes(role)) {
    return (
      <div className="mx-auto max-w-xl py-16">
        <EmptyState title="You don't have access to this area"
                    description={role === "INSTRUCTOR" ? "Apply to teach to unlock the instructor studio." : "This area is restricted to administrators."}
                    action={role === "INSTRUCTOR" ? <Link href="/teach"><Button>Become an instructor</Button></Link> : undefined} />
      </div>
    );
  }
  return <>{children}</>;
}
