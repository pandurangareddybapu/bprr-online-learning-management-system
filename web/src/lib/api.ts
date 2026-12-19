"use client";

import { createApiClient, type ApiClient, type Me } from "@lms/api-client";
import { useQuery } from "@tanstack/react-query";
import { useMemo } from "react";
import { useAuth } from "./auth";
import { config } from "./config";

export function useApi(): ApiClient {
  const { getToken } = useAuth();
  return useMemo(() => createApiClient({ baseUrl: config.apiUrl, getToken }), [getToken]);
}

/** The signed-in platform user with roles/permissions (authoritative, from the API, not the token). */
export function useMe() {
  const api = useApi();
  const { user, ready } = useAuth();
  const q = useQuery<Me>({ queryKey: ["me", user?.profile.sub], queryFn: () => api.me.get(), enabled: ready && !!user, staleTime: 60_000 });
  const roles = q.data?.roles ?? [];
  return {
    ...q,
    me: q.data,
    signedIn: !!user,
    isInstructor: roles.includes("INSTRUCTOR"),
    isAdmin: roles.includes("ADMIN"),
    can: (perm: string) => q.data?.permissions.includes(perm) ?? false,
  };
}
