import { useQuery } from "@tanstack/react-query";
import { Link } from "expo-router";
import { FlatList, Pressable, RefreshControl, Text, View } from "react-native";
import { useApi } from "@/api";
import { useAuth } from "@/auth";
import { Button, Card, Empty, Loading, ProgressBar, s } from "@/ui";

export default function Learning() {
  const api = useApi();
  const { signedIn, signIn } = useAuth();
  const q = useQuery({ queryKey: ["my-courses"], queryFn: () => api.me.enrollments(), enabled: signedIn });
  if (!signedIn) return <Empty title="Sign in to see your courses"><Button title="Sign in" onPress={signIn} /></Empty>;
  if (q.isLoading) return <Loading />;
  return (
    <View style={s.screen}>
      <FlatList contentContainerStyle={s.pad} data={q.data?.items ?? []} keyExtractor={(i) => i.enrollment.id}
                refreshControl={<RefreshControl refreshing={q.isRefetching} onRefresh={() => { void q.refetch(); }} />}
                ListEmptyComponent={<Empty title="You haven't enrolled in any courses yet" />}
                renderItem={({ item }) => (
                  <Link href={{ pathname: "/learn/[courseId]", params: { courseId: item.enrollment.courseId } }} asChild>
                    <Pressable accessibilityRole="link">
                      <Card>
                        <Text style={s.h2}>{item.title}</Text>
                        <ProgressBar value={item.enrollment.progressPercent} />
                        <Text style={s.muted}>{item.enrollment.progressPercent}% complete{item.accessible ? "" : " · access paused"}</Text>
                      </Card>
                    </Pressable>
                  </Link>
                )} />
    </View>
  );
}
