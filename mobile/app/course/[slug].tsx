import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { router, useLocalSearchParams } from "expo-router";
import * as WebBrowser from "expo-web-browser";
import { Alert, ScrollView, Text } from "react-native";
import { ApiError, formatDuration, formatMoney } from "@lms/api-client";
import { useApi } from "@/api";
import { useAuth } from "@/auth";
import { config } from "@/config";
import { Button, Card, Loading, s } from "@/ui";

export default function CourseScreen() {
  const { slug } = useLocalSearchParams<{ slug: string }>();
  const api = useApi();
  const qc = useQueryClient();
  const { signedIn, signIn } = useAuth();
  const course = useQuery({ queryKey: ["course", slug], queryFn: () => api.catalog.course(slug) });
  const enrollment = useQuery({
    queryKey: ["enrollment", course.data?.id], enabled: signedIn && !!course.data,
    queryFn: () => api.me.enrollment(course.data!.id).catch((e) => (e instanceof ApiError && e.status === 404 ? null : Promise.reject(e))),
  });
  const enroll = useMutation({
    mutationFn: () => api.learn.enroll(course.data!.id),
    onSuccess: () => { qc.invalidateQueries({ queryKey: ["my-courses"] }); router.push({ pathname: "/learn/[courseId]", params: { courseId: course.data!.id } }); },
    onError: (e) => {
      if (e instanceof ApiError && e.code === "purchase_required") {
        // Purchases complete on the web checkout (also keeps store billing rules for digital goods explicit per platform).
        void WebBrowser.openBrowserAsync(`${config.webUrl}/courses/${slug}`).then(() => qc.invalidateQueries({ queryKey: ["enrollment"] }));
      } else Alert.alert("Could not enroll", e instanceof Error ? e.message : "Try again");
    },
  });
  if (course.isLoading || !course.data) return <Loading />;
  const c = course.data;
  return (
    <ScrollView style={s.screen} contentContainerStyle={s.pad}>
      <Text style={s.h1} accessibilityRole="header">{c.title}</Text>
      {c.subtitle ? <Text style={s.body}>{c.subtitle}</Text> : null}
      <Text style={s.muted}>{c.instructor.displayName} · ★ {c.ratingAvg.toFixed(1)} · {c.enrollmentCount} learners · {formatDuration(c.durationSeconds)}</Text>
      <Text style={[s.h2, { marginTop: 8 }]}>{formatMoney(c.priceMinor, c.currency)}</Text>
      {!signedIn ? <Button title="Sign in to enroll" onPress={signIn} />
        : enrollment.data ? <Button title="Go to course" onPress={() => router.push({ pathname: "/learn/[courseId]", params: { courseId: c.id } })} />
        : <Button title={c.priceMinor === 0 ? "Enroll for free" : c.subscriptionEligible ? "Start with Plus / Buy" : "Buy course"} loading={enroll.isPending} onPress={() => enroll.mutate()} />}
      {c.outcomes.length > 0 && <Card><Text style={s.h2}>What you'll learn</Text>{c.outcomes.map((o) => <Text key={o} style={s.body}>✓ {o}</Text>)}</Card>}
      {c.sections.map((sec) => (
        <Card key={sec.id}>
          <Text style={s.h2}>{sec.title}</Text>
          {sec.lessons.map((l) => <Text key={l.id} style={s.body}>{l.title} · {formatDuration(l.durationSeconds)}{l.preview ? " · preview" : ""}</Text>)}
        </Card>
      ))}
      {c.description ? <Card><Text style={s.body}>{c.description}</Text></Card> : null}
    </ScrollView>
  );
}
