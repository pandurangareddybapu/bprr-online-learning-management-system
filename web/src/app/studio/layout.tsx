import { RequireAuth } from "@/components/RequireAuth";
import { SectionNav } from "@/components/SectionNav";

export default function StudioLayout({ children }: { children: React.ReactNode }) {
  return (
    <RequireAuth role="INSTRUCTOR">
      <div className="mx-auto grid max-w-7xl gap-8 px-4 py-8 md:grid-cols-[200px_1fr]">
        <aside><SectionNav title="Instructor studio" items={[["/studio", "Courses"], ["/studio/analytics", "Analytics"], ["/studio/earnings", "Earnings & payouts"], ["/studio/coupons", "Coupons"]]} /></aside>
        <div>{children}</div>
      </div>
    </RequireAuth>
  );
}
