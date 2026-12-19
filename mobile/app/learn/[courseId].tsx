import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useLocalSearchParams } from "expo-router";
import { useEvent } from "expo";
import { useVideoPlayer, VideoView } from "expo-video";
import { useEffect, useRef, useState } from "react";
import { Pressable, ScrollView, Text, View } from "react-native";
import { formatDuration, type LessonContent } from "@lms/api-client";
import { useApi } from "@/api";
import { Button, Card, Loading, ProgressBar, colors, s } from "@/ui";

function Player({ lesson, startAt, onProgress, onEnded }: { lesson: LessonContent; startAt: number; onProgress: (pos: number, delta: number) => void; onEnded: () => void }) {
  const player = useVideoPlayer({ uri: lesson.playback!.manifestUrl, contentType: "hls" }, (p) => {
    p.timeUpdateEventInterval = 1;
    if (startAt > 5) p.currentTime = startAt;
    p.play();
  });
  const last = useRef(startAt);
  const watched = useRef(0);
  const time = useEvent(player, "timeUpdate");
  const { status } = useEvent(player, "statusChange", { status: player.status });
  useEffect(() => {
    if (!time) return;
    const d = time.currentTime - last.current;
    if (d > 0 && d < 2.5 && player.playing) watched.current += d;
    last.current = time.currentTime;
    if (watched.current >= 15) { onProgress(Math.floor(time.currentTime), Math.floor(watched.current)); watched.current = 0; }
  }, [time, player, onProgress]);
  useEffect(() => {
    const sub = player.addListener("playToEnd", onEnded);
    return () => sub.remove();
  }, [player, onEnded]);
  return (
    <View>
      <VideoView player={player} style={{ width: "100%", aspectRatio: 16 / 9, backgroundColor: "#000" }} nativeControls allowsPictureInPicture
                 accessibilityLabel={`Video: ${lesson.title}`} />
      {status === "error" && <Text style={{ color: colors.danger }}>Playback failed. Pull to retry.</Text>}
    </View>
  );
}

export default function LearnScreen() {
  const { courseId } = useLocalSearchParams<{ courseId: string }>();
  const api = useApi();
  const qc = useQueryClient();
  const player = useQuery({ queryKey: ["player", courseId], queryFn: () => api.learn.player(courseId) });
  const [current, setCurrent] = useState<string | null>(null);
  const lessonId = current ?? player.data?.resumeLessonId ?? null;
  const meta = player.data?.lessons.find((l) => l.id === lessonId);
  const lesson = useQuery({ queryKey: ["lesson", lessonId], queryFn: () => api.learn.lesson(lessonId!), enabled: !!lessonId && !meta?.locked });
  const progress = useMutation({
    mutationFn: (v: { pos: number; delta: number; done?: boolean }) => api.learn.progress(lessonId!, v.pos, v.delta, v.done),
    onSuccess: () => qc.invalidateQueries({ queryKey: ["player", courseId] }),
  });
  if (player.isLoading || !player.data) return <Loading />;
  const p = player.data;
  return (
    <ScrollView style={s.screen}>
      {lesson.data?.playback && (
        <Player key={lesson.data.id} lesson={lesson.data} startAt={meta?.completed ? 0 : meta?.positionSeconds ?? 0}
                onProgress={(pos, delta) => p.hasAccess && progress.mutate({ pos, delta })} onEnded={() => p.hasAccess && progress.mutate({ pos: lesson.data!.durationSeconds, delta: 0, done: true })} />
      )}
      <View style={s.pad}>
        {lesson.data && <Text style={s.h2}>{lesson.data.title}</Text>}
        {lesson.data?.type === "ARTICLE" && <Card><Text style={s.body}>{lesson.data.articleBody}</Text></Card>}
        {lesson.data && lesson.data.type !== "VIDEO" && p.hasAccess && !meta?.completed && (
          <Button title="Mark complete" variant="secondary" onPress={() => progress.mutate({ pos: 0, delta: 0, done: true })} />
        )}
        <ProgressBar value={p.progressPercent} />
        <Text style={s.muted}>{p.progressPercent}% complete</Text>
        {p.lessons.map((l) => (
          <Pressable key={l.id} disabled={l.locked} onPress={() => setCurrent(l.id)} accessibilityRole="button"
                     accessibilityState={{ selected: l.id === lessonId, disabled: l.locked }}
                     style={{ padding: 12, borderRadius: 8, backgroundColor: l.id === lessonId ? "#eef4ff" : "#fff", opacity: l.locked ? 0.5 : 1 }}>
            <Text style={s.body}>{l.completed ? "✓ " : l.locked ? "🔒 " : "○ "}{l.title}</Text>
            <Text style={s.muted}>{l.type.toLowerCase()} · {formatDuration(l.durationSeconds)}</Text>
          </Pressable>
        ))}
      </View>
    </ScrollView>
  );
}
