import { createApiClient, type ApiClient } from "@lms/api-client";
import { useQuery } from "@tanstack/react-query";
import { useMemo } from "react";
import { useAuth } from "./auth";
import { config } from "./config";

export function useApi(): ApiClient {
  const { getToken } = useAuth();
  return useMemo(() => createApiClient({ baseUrl: config.apiUrl, getToken }), [getToken]);
}

export function useMe() {
  const api = useApi();
  const { signedIn } = useAuth();
  const q = useQuery({ queryKey: ["me", signedIn], queryFn: () => api.me.get(), enabled: signedIn, staleTime: 60_000 });
  return { ...q, me: q.data, isInstructor: q.data?.roles.includes("INSTRUCTOR") ?? false };
}
