import Link from "next/link";
import { serverApi, safe } from "@/lib/server-api";
import { Card, EmptyState } from "@/components/ui";

export const dynamic = "force-dynamic";

type Path = { id: string; slug: string; title: string; description?: string; courses: { id: string; slug: string; title: string }[] };

export default async function PathsPage() {
  const paths = await safe(serverApi.raw.get<Path[]>("/api/v1/learning-paths"), []);
  return (
    <div className="mx-auto max-w-5xl px-4 py-10">
      <h1 className="mb-6 text-3xl font-bold">Learning paths</h1>
      {!paths.length ? <EmptyState title="Learning paths are coming soon" /> : (
        <div className="space-y-4">{paths.map((p) => (
          <Card key={p.id} className="p-6">
            <h2 className="text-xl font-semibold">{p.title}</h2>
            {p.description && <p className="mt-1 text-slate-600">{p.description}</p>}
            <ol className="mt-3 list-decimal space-y-1 pl-6 text-sm">{p.courses.map((c) => <li key={c.id}><Link className="text-brand-700 underline" href={`/courses/${c.slug}`}>{c.title}</Link></li>)}</ol>
          </Card>
        ))}</div>
      )}
    </div>
  );
}
