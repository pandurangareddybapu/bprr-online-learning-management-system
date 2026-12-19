import type { ApiClient } from "./client";
import type { UploadPurpose, MediaAsset } from "./types";

export interface UploadProgress { uploadedBytes: number; totalBytes: number; partsDone: number; totalParts: number }

/**
 * Resumable multipart upload: parts are PUT directly to object storage via short-lived presigned URLs.
 * On retry/resume, parts the server already has are skipped. Large media never passes through the API servers.
 */
export async function resumableUpload(
  api: ApiClient,
  courseId: string,
  file: { name: string; type: string; size: number; slice: (start: number, end: number) => Blob },
  purpose: UploadPurpose,
  opts: { lessonId?: string; sessionId?: string; concurrency?: number; onProgress?: (p: UploadProgress) => void; signal?: AbortSignal } = {},
): Promise<{ sessionId: string; asset: MediaAsset }> {
  const session = opts.sessionId
    ? (await api.studio.uploadStatus(opts.sessionId)).session
    : await api.studio.createUpload(courseId, { purpose, lessonId: opts.lessonId, filename: file.name, contentType: file.type, sizeBytes: file.size });
  const done = new Set((await api.studio.uploadStatus(session.sessionId)).uploadedParts);
  const pending = Array.from({ length: session.totalParts }, (_, i) => i + 1).filter((n) => !done.has(n));
  let uploadedBytes = [...done].reduce((s, n) => s + partLength(n), 0);

  function partLength(n: number) {
    return Math.min(session.partSize, file.size - (n - 1) * session.partSize);
  }
  const report = () => opts.onProgress?.({ uploadedBytes, totalBytes: file.size, partsDone: done.size, totalParts: session.totalParts });
  report();

  const queue = [...pending];
  async function worker() {
    while (queue.length) {
      if (opts.signal?.aborted) throw new DOMException("Upload aborted", "AbortError");
      const batch = queue.splice(0, 5);
      const urls = await api.studio.presignParts(session.sessionId, batch);
      for (const { partNumber, url } of urls) {
        const start = (partNumber - 1) * session.partSize;
        const blob = file.slice(start, start + partLength(partNumber));
        for (let attempt = 1; ; attempt++) {
          try {
            const res = await fetch(url, { method: "PUT", body: blob, signal: opts.signal });
            if (!res.ok) throw new Error(`Part ${partNumber} failed with HTTP ${res.status}`);
            break;
          } catch (e) {
            if (attempt >= 4 || opts.signal?.aborted) throw e;
            await new Promise((r) => setTimeout(r, 500 * 2 ** attempt));
          }
        }
        done.add(partNumber);
        uploadedBytes += partLength(partNumber);
        report();
      }
    }
  }
  await Promise.all(Array.from({ length: Math.max(1, opts.concurrency ?? 3) }, worker));
  const asset = await api.studio.completeUpload(session.sessionId);
  return { sessionId: session.sessionId, asset };
}
