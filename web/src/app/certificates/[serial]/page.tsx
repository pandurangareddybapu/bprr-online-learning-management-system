import { notFound } from "next/navigation";
import { formatDate } from "@lms/api-client";
import { serverApi, safe } from "@/lib/server-api";
import { config } from "@/lib/config";
import { PrintButton } from "./print";

export const dynamic = "force-dynamic";

/** Public, shareable certificate page; authenticity is checked live against the API by serial. */
export default async function CertificatePage({ params }: { params: Promise<{ serial: string }> }) {
  const { serial } = await params;
  const c = await safe(serverApi.catalog.verifyCertificate(serial), null);
  if (!c) notFound();
  return (
    <div className="mx-auto max-w-4xl px-4 py-10">
      <div className="rounded-2xl border-8 border-double border-brand-600 bg-white p-12 text-center shadow-sm">
        <p className="text-sm uppercase tracking-[0.3em] text-slate-500">Certificate of completion</p>
        <p className="mt-8 text-sm text-slate-600">This certifies that</p>
        <p className="mt-2 text-4xl font-bold">{c.learnerName}</p>
        <p className="mt-6 text-sm text-slate-600">has successfully completed</p>
        <p className="mt-2 text-2xl font-semibold">{c.courseTitle}</p>
        <p className="mt-6 text-sm text-slate-600">taught by {c.instructorName} · issued {formatDate(c.issuedAt)}</p>
        <p className="mt-10 font-mono text-xs text-slate-500">{config.siteName} · Certificate ID {c.serial} · {c.valid ? "Valid" : "Revoked"}</p>
      </div>
      <div className="mt-4 flex justify-center print:hidden"><PrintButton /></div>
    </div>
  );
}
