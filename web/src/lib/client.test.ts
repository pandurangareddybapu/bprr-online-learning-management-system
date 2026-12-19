import { describe, expect, it, vi } from "vitest";
import { ApiError, createApiClient, formatClock, formatDuration, formatMoney, resumableUpload } from "@lms/api-client";

describe("formatting", () => {
  it("formats INR minor units", () => {
    expect(formatMoney(0)).toBe("Free");
    expect(formatMoney(49_900)).toBe("₹499");
    expect(formatMoney(49_950)).toBe("₹499.50");
  });
  it("formats durations and clocks", () => {
    expect(formatDuration(3_725)).toBe("1h 2m");
    expect(formatDuration(59)).toBe("59s");
    expect(formatClock(3_725)).toBe("1:02:05");
    expect(formatClock(65)).toBe("1:05");
  });
});

describe("api client", () => {
  it("sends bearer token and idempotency key, and maps problem details to ApiError", async () => {
    const fetchImpl = vi.fn().mockResolvedValue(new Response(JSON.stringify({ status: 422, code: "already_owned", detail: "You already own it" }), { status: 422 }));
    const api = createApiClient({ baseUrl: "https://api.test/", getToken: () => "tok", fetchImpl });
    const err = await api.commerce.checkout({ courseIds: ["c1"] }, "key-1").catch((e) => e);
    expect(err).toBeInstanceOf(ApiError);
    expect(err.code).toBe("already_owned");
    const [url, init] = fetchImpl.mock.calls[0];
    expect(url).toBe("https://api.test/api/v1/checkout");
    expect(init.headers.Authorization).toBe("Bearer tok");
    expect(init.headers["Idempotency-Key"]).toBe("key-1");
  });

  it("serialises array query params", async () => {
    const fetchImpl = vi.fn().mockResolvedValue(new Response("{}", { status: 200 }));
    await createApiClient({ baseUrl: "https://api.test", fetchImpl }).commerce.quote(["a", "b"], "SAVE10");
    expect(fetchImpl.mock.calls[0][0]).toBe("https://api.test/api/v1/pricing/quote?courseIds=a&courseIds=b&couponCode=SAVE10");
  });
});

describe("resumable upload", () => {
  it("skips parts already stored and completes", async () => {
    const MB = 1024 * 1024;
    const session = { sessionId: "s1", assetId: "a1", kind: "VIDEO", status: "ACTIVE", partSize: 5 * MB, totalParts: 3, sizeBytes: 12 * MB, expiresAt: "" };
    const api: any = {
      studio: {
        uploadStatus: vi.fn().mockResolvedValue({ session, uploadedParts: [1] }),
        presignParts: vi.fn(async (_: string, nums: number[]) => nums.map((n) => ({ partNumber: n, url: `https://s3.test/p${n}` }))),
        completeUpload: vi.fn().mockResolvedValue({ id: "a1", status: "PROCESSING" }),
      },
    };
    const put = vi.fn().mockResolvedValue(new Response(null, { status: 200 }));
    vi.stubGlobal("fetch", put);
    const progress: number[] = [];
    const file = { name: "v.mp4", type: "video/mp4", size: 12 * MB, slice: (a: number, b: number) => new Blob([new Uint8Array(b - a)]) };
    const r = await resumableUpload(api, "c1", file, "LESSON_VIDEO", { sessionId: "s1", concurrency: 1, onProgress: (p) => progress.push(p.partsDone) });
    expect(put).toHaveBeenCalledTimes(2);
    expect(put.mock.calls.map((c) => c[0])).toEqual(["https://s3.test/p2", "https://s3.test/p3"]);
    expect((put.mock.calls[1][1].body as Blob).size).toBe(2 * MB);
    expect(progress.at(-1)).toBe(3);
    expect(r.asset.status).toBe("PROCESSING");
    vi.unstubAllGlobals();
  });
});
