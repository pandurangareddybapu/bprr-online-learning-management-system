"use client";

import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { useApi } from "@/lib/api";
import { Pagination } from "@/components/Pagination";
import { Card, Input, Spinner } from "@/components/ui";

export default function Audit() {
  const api = useApi();
  const [resourceType, setType] = useState("");
  const [action, setAction] = useState("");
  const [page, setPage] = useState(0);
  const logs = useQuery({ queryKey: ["audit", resourceType, action, page], queryFn: () => api.admin.auditLogs({ resourceType: resourceType || undefined, action: action || undefined, page }) });
  return (
    <div className="space-y-4">
      <h1 className="text-2xl font-bold">Audit log</h1>
      <div className="flex gap-2">
        <Input aria-label="Resource type" placeholder="Resource type (e.g. course, order)" value={resourceType} onChange={(e) => { setPage(0); setType(e.target.value); }} />
        <Input aria-label="Action" placeholder="Action (e.g. refund.approved)" value={action} onChange={(e) => { setPage(0); setAction(e.target.value); }} />
      </div>
      {logs.isLoading ? <Spinner /> : (
        <Card className="overflow-x-auto">
          <table className="w-full text-xs">
            <thead className="bg-slate-50 text-left"><tr><th className="p-2">Time (UTC)</th><th className="p-2">Action</th><th className="p-2">Resource</th><th className="p-2">Actor</th><th className="p-2">Details</th><th className="p-2">IP</th><th className="p-2">Correlation</th></tr></thead>
            <tbody>{logs.data?.items.map((l) => (
              <tr key={l.id} className="border-t border-slate-100 align-top">
                <td className="whitespace-nowrap p-2">{l.occurredAt.replace("T", " ").slice(0, 19)}</td><td className="p-2 font-mono">{l.action}</td>
                <td className="p-2">{l.resourceType}:{l.resourceId?.slice(0, 8)}</td><td className="p-2">{l.actorId?.slice(0, 8) ?? "system"}</td>
                <td className="max-w-xs truncate p-2" title={l.details}>{l.details}</td><td className="p-2">{l.ipAddress}</td><td className="p-2 font-mono">{l.correlationId?.slice(0, 8)}</td>
              </tr>
            ))}</tbody>
          </table>
        </Card>
      )}
      {logs.data && <Pagination page={page} totalPages={logs.data.totalPages} onPage={setPage} />}
    </div>
  );
}
