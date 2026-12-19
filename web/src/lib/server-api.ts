import "server-only";
import { createApiClient } from "@lms/api-client";
import { config } from "./config";

/** Anonymous API client for server components (public catalog pages, SEO). Responses are cached briefly. */
export const serverApi = createApiClient({
  baseUrl: config.internalApiUrl,
  fetchImpl: (input, init) => fetch(input, { ...init, next: { revalidate: 60 } } as RequestInit),
});

export async function safe<T>(p: Promise<T>, fallback: T): Promise<T> {
  try {
    return await p;
  } catch {
    return fallback;
  }
}
