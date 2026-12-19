"use client";

import { useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import { userManager } from "@/lib/auth";
import { Spinner } from "@/components/ui";

export default function AuthCallback() {
  const router = useRouter();
  const [error, setError] = useState<string | null>(null);
  useEffect(() => {
    userManager()!.signinRedirectCallback()
      .then((u) => {
        const returnTo = (u.state as { returnTo?: string } | undefined)?.returnTo ?? "/";
        // Only allow same-origin relative redirects (open-redirect protection).
        router.replace(returnTo.startsWith("/") && !returnTo.startsWith("//") ? returnTo : "/");
      })
      .catch((e) => setError(e instanceof Error ? e.message : "Sign-in failed"));
  }, [router]);
  return error ? <p role="alert" className="mx-auto max-w-md py-24 text-center text-red-700">Sign-in failed: {error}</p> : <Spinner label="Signing you in" />;
}
