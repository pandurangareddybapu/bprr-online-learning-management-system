import { RequireAuth } from "@/components/RequireAuth";
import { SectionNav } from "@/components/SectionNav";

export default function AdminLayout({ children }: { children: React.ReactNode }) {
  return (
    <RequireAuth role="ADMIN">
      <div className="mx-auto grid max-w-7xl gap-8 px-4 py-8 md:grid-cols-[200px_1fr]">
        <aside><SectionNav title="Administration" items={[["/admin", "Overview"], ["/admin/courses", "Course review"], ["/admin/instructors", "Instructors"],
          ["/admin/users", "Users"], ["/admin/refunds", "Refunds"], ["/admin/finance", "Finance"], ["/admin/moderation", "Moderation"], ["/admin/audit", "Audit log"]]} /></aside>
        <div>{children}</div>
      </div>
    </RequireAuth>
  );
}
