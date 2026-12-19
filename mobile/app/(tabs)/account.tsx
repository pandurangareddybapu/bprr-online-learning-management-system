import { useMutation, useQuery } from "@tanstack/react-query";
import { useEffect } from "react";
import { Alert, ScrollView, Text } from "react-native";
import { formatDate } from "@lms/api-client";
import { useApi, useMe } from "@/api";
import { useAuth } from "@/auth";
import { registerForPush } from "@/push";
import { Button, Card, Empty, s } from "@/ui";

export default function Account() {
  const { signedIn, signIn, signOut } = useAuth();
  const api = useApi();
  const { me } = useMe();
  const sub = useQuery({ queryKey: ["subscription"], queryFn: () => api.commerce.subscription(), enabled: signedIn });
  const certs = useQuery({ queryKey: ["certificates"], queryFn: () => api.me.certificates(), enabled: signedIn });
  const notifications = useQuery({ queryKey: ["notifications"], queryFn: () => api.me.notifications(), enabled: signedIn });
  const del = useMutation({ mutationFn: () => api.me.delete(), onSuccess: signOut });
  useEffect(() => { if (signedIn) void registerForPush(api).catch(() => undefined); }, [signedIn, api]);
  if (!signedIn) return <Empty title="Welcome"><Button title="Sign in or create account" onPress={signIn} /></Empty>;
  return (
    <ScrollView style={s.screen} contentContainerStyle={s.pad}>
      <Card><Text style={s.h2}>{me?.displayName}</Text><Text style={s.muted}>{me?.email}</Text></Card>
      <Card>
        <Text style={s.h2}>Subscription</Text>
        <Text style={s.body}>{sub.data ? `${sub.data.planName} · ${sub.data.status} · until ${formatDate(sub.data.currentPeriodEnd)}` : "No active subscription"}</Text>
      </Card>
      <Card>
        <Text style={s.h2}>Certificates</Text>
        {certs.data?.length ? certs.data.map((c) => <Text key={c.id} style={s.body}>{c.courseTitle} · {c.serial}</Text>) : <Text style={s.muted}>None yet</Text>}
      </Card>
      <Card>
        <Text style={s.h2}>Notifications</Text>
        {notifications.data?.items.slice(0, 10).map((n) => <Text key={n.id} style={[s.body, !n.read && { fontWeight: "600" }]}>{n.title}</Text>)}
      </Card>
      <Button title="Sign out" variant="secondary" onPress={signOut} />
      <Button title="Delete account" variant="secondary" loading={del.isPending}
              onPress={() => Alert.alert("Delete account?", "This permanently erases your personal data.", [{ text: "Cancel", style: "cancel" }, { text: "Delete", style: "destructive", onPress: () => del.mutate() }])} />
    </ScrollView>
  );
}
