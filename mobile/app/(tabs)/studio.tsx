import { useQuery } from "@tanstack/react-query";
import { ScrollView, Text } from "react-native";
import { formatMoney } from "@lms/api-client";
import { useApi } from "@/api";
import { Card, Loading, s } from "@/ui";

/** Instructor companion: course status, learners and earnings at a glance. Authoring is done on the web studio. */
export default function Studio() {
  const api = useApi();
  const courses = useQuery({ queryKey: ["studio-courses"], queryFn: () => api.studio.courses() });
  const earnings = useQuery({ queryKey: ["earnings"], queryFn: () => api.studio.earnings() });
  if (courses.isLoading || earnings.isLoading) return <Loading />;
  const e = earnings.data;
  return (
    <ScrollView style={s.screen} contentContainerStyle={s.pad}>
      {e && (
        <Card>
          <Text style={s.h2}>Earnings</Text>
          <Text style={s.body}>Available: {formatMoney(e.availableMinor)}</Text>
          <Text style={s.body}>Pending: {formatMoney(e.pendingMinor)}</Text>
          <Text style={s.muted}>Lifetime: {formatMoney(e.lifetimeEarnedMinor)} · Paid out: {formatMoney(e.paidOutMinor)}</Text>
        </Card>
      )}
      {courses.data?.items.map((c) => (
        <Card key={c.id}>
          <Text style={s.h2}>{c.title}</Text>
          <Text style={s.muted}>{c.status.replace("_", " ")} · {c.enrollmentCount} learners · ★ {c.ratingAvg.toFixed(1)}</Text>
        </Card>
      ))}
    </ScrollView>
  );
}
