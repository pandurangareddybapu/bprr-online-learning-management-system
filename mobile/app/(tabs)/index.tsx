import { useQuery } from "@tanstack/react-query";
import { Link } from "expo-router";
import { useState } from "react";
import { FlatList, Image, Pressable, RefreshControl, Text, TextInput, View } from "react-native";
import { formatMoney, type CourseCard } from "@lms/api-client";
import { useApi } from "@/api";
import { Card, Empty, Loading, s } from "@/ui";

function Item({ c }: { c: CourseCard }) {
  return (
    <Link href={{ pathname: "/course/[slug]", params: { slug: c.slug } }} asChild>
      <Pressable accessibilityRole="link" accessibilityLabel={`${c.title} by ${c.instructorName}, ${formatMoney(c.priceMinor)}`}>
        <Card>
          {c.thumbnailUrl ? <Image source={{ uri: c.thumbnailUrl }} style={{ width: "100%", aspectRatio: 16 / 9, borderRadius: 8 }} accessibilityIgnoresInvertColors /> : null}
          <Text style={s.h2}>{c.title}</Text>
          <Text style={s.muted}>{c.instructorName} · ★ {c.ratingAvg ? c.ratingAvg.toFixed(1) : "New"} ({c.ratingCount})</Text>
          <Text style={[s.body, { fontWeight: "700" }]}>{formatMoney(c.priceMinor, c.currency)}{c.subscriptionEligible ? "  ·  In Plus" : ""}</Text>
        </Card>
      </Pressable>
    </Link>
  );
}

export default function Explore() {
  const api = useApi();
  const [q, setQ] = useState("");
  const [query, setQuery] = useState("");
  const courses = useQuery({ queryKey: ["courses", query], queryFn: () => api.catalog.search({ q: query || undefined, size: 30 }) });
  return (
    <View style={s.screen}>
      <View style={{ padding: 16, paddingBottom: 0 }}>
        <TextInput style={s.input} placeholder="Search courses" value={q} onChangeText={setQ} onSubmitEditing={() => setQuery(q.trim())}
                   returnKeyType="search" accessibilityLabel="Search courses" />
      </View>
      {courses.isLoading ? <Loading /> : (
        <FlatList contentContainerStyle={s.pad} data={courses.data?.items ?? []} keyExtractor={(c) => c.id} renderItem={({ item }) => <Item c={item} />}
                  refreshControl={<RefreshControl refreshing={courses.isRefetching} onRefresh={() => { void courses.refetch(); }} />}
                  ListEmptyComponent={<Empty title={courses.error ? "Couldn't load courses" : "No courses found"} />} />
      )}
    </View>
  );
}
