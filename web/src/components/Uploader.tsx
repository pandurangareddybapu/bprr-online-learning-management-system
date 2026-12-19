"use client";

import { useRef, useState } from "react";
import { resumableUpload, type UploadPurpose, type UploadProgress } from "@lms/api-client";
import { useApi } from "@/lib/api";
import { toast } from "@/lib/toast";
import { Button, Progress } from "./ui";

const ACCEPT: Record<UploadPurpose, string> = {
  LESSON_VIDEO: "video/mp4,video/quicktime,video/webm,video/x-matroska",
  PROMO_VIDEO: "video/mp4,video/quicktime,video/webm",
  THUMBNAIL: "image/jpeg,image/png,image/webp",
  RESOURCE: "application/pdf,application/zip,.docx,.pptx,.xlsx",
  SUBTITLE: "text/vtt,.vtt",
};

/** Chunked, resumable upload directly to object storage. Interrupted uploads resume from the last stored part. */
export function Uploader({ courseId, purpose, lessonId, label, onDone }: { courseId: string; purpose: UploadPurpose; lessonId?: string; label: string; onDone?: () => void }) {
  const api = useApi();
  const input = useRef<HTMLInputElement>(null);
  const [progress, setProgress] = useState<UploadProgress | null>(null);
  const [busy, setBusy] = useState(false);
  const abort = useRef<AbortController | null>(null);
  const resumeKey = `upload:${courseId}:${purpose}:${lessonId ?? ""}`;

  async function start(file: File) {
    setBusy(true);
    abort.current = new AbortController();
    const saved = sessionStorage.getItem(resumeKey);
    const contentType = file.type || (file.name.endsWith(".vtt") ? "text/vtt" : "application/octet-stream");
    try {
      const { asset } = await resumableUpload(api, courseId, { name: file.name, type: contentType, size: file.size, slice: (a, b) => file.slice(a, b) }, purpose, {
        lessonId, sessionId: saved && JSON.parse(saved).name === file.name && JSON.parse(saved).size === file.size ? JSON.parse(saved).sessionId : undefined,
        onProgress: setProgress, signal: abort.current.signal,
      }).catch(async (e) => { throw e; });
      sessionStorage.removeItem(resumeKey);
      if (asset.status === "FAILED") toast.error(new Error(asset.failureReason ?? "Upload rejected"));
      else toast.success(purpose.endsWith("VIDEO") ? "Upload complete - processing video" : "Upload complete");
      onDone?.();
    } catch (e) {
      if ((e as Error).name !== "AbortError") toast.error(e);
    } finally {
      setBusy(false);
      setProgress(null);
    }
  }

  return (
    <div className="space-y-2">
      <input ref={input} type="file" className="hidden" accept={ACCEPT[purpose]} aria-label={label}
             onChange={(e) => { const f = e.target.files?.[0]; if (f) void start(f); e.target.value = ""; }} />
      {!busy ? (
        <Button type="button" variant="secondary" size="sm" onClick={() => input.current?.click()}>{label}</Button>
      ) : (
        <div className="space-y-1">
          <Progress value={progress ? (progress.uploadedBytes / progress.totalBytes) * 100 : 0} label="Upload progress" />
          <div className="flex items-center justify-between text-xs text-slate-600">
            <span>{progress ? `${Math.round((progress.uploadedBytes / progress.totalBytes) * 100)}% · part ${progress.partsDone}/${progress.totalParts}` : "Preparing..."}</span>
            <button type="button" className="text-red-600" onClick={() => abort.current?.abort()}>Pause</button>
          </div>
        </div>
      )}
    </div>
  );
}
