"use client";

import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { formatDate } from "@lms/api-client";
import { useApi } from "@/lib/api";
import { toast } from "@/lib/toast";
import { Pagination } from "@/components/Pagination";
import { Badge, Button, Card, Input, Spinner } from "@/components/ui";

export default function AdminUsers() {
  const api = useApi();
  const qc = useQueryClient();
  const [q, setQ] = useState("");
  const [search, setSearch] = useState("");
  const [page, setPage] = useState(0);
  const users = useQuery({ queryKey: ["admin-users", search, page], queryFn: () => api.admin.users(search || undefined, page) });
  const refresh = () => qc.invalidateQueries({ queryKey: ["admin-users"] });
  const suspend = useMutation({ mutationFn: (id: string) => api.admin.suspendUser(id, prompt("Reason for suspension") || "Policy violation"), onSuccess: refresh, onError: toast.error });
  const reinstate = useMutation({ mutationFn: (id: string) => api.admin.reinstateUser(id), onSuccess: refresh, onError: toast.error });
  return (
    <div className="space-y-4">
      <h1 className="text-2xl font-bold">Users</h1>
      <form className="flex gap-2" onSubmit={(e) => { e.preventDefault(); setPage(0); setSearch(q); }}>
        <Input aria-label="Search users" placeholder="Search by name or email" value={q} onChange={(e) => setQ(e.target.value)} /><Button variant="secondary">Search</Button>
      </form>
      {users.isLoading ? <Spinner /> : (
        <Card className="overflow-x-auto">
          <table className="w-full text-sm">
            <thead className="bg-slate-50 text-left"><tr><th className="p-3">Name</th><th className="p-3">Email</th><th className="p-3">Roles</th><th className="p-3">Joined</th><th className="p-3">Status</th><th className="p-3" /></tr></thead>
            <tbody>{users.data?.items.map((u) => (
              <tr key={u.id} className="border-t border-slate-100">
                <td className="p-3">{u.displayName}</td><td className="p-3">{u.email}</td><td className="p-3">{u.roles.join(", ")}</td><td className="p-3">{formatDate(u.createdAt)}</td>
                <td className="p-3"><Badge tone={u.status === "ACTIVE" ? "success" : "danger"}>{u.status}</Badge></td>
                <td className="p-3">{u.status === "ACTIVE" ? <Button size="sm" variant="ghost" onClick={() => suspend.mutate(u.id)}>Suspend</Button>
                  : u.status === "SUSPENDED" ? <Button size="sm" variant="ghost" onClick={() => reinstate.mutate(u.id)}>Reinstate</Button> : null}</td>
              </tr>
            ))}</tbody>
          </table>
        </Card>
      )}
      {users.data && <Pagination page={page} totalPages={users.data.totalPages} onPage={setPage} />}
    </div>
  );
}
