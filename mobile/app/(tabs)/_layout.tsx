import { Tabs } from "expo-router";
import { useMe } from "@/api";

export default function TabsLayout() {
  const { isInstructor } = useMe();
  return (
    <Tabs screenOptions={{ tabBarActiveTintColor: "#2453e0" }}>
      <Tabs.Screen name="index" options={{ title: "Explore", tabBarAccessibilityLabel: "Explore courses" }} />
      <Tabs.Screen name="learning" options={{ title: "My learning" }} />
      <Tabs.Screen name="studio" options={{ title: "Studio", href: isInstructor ? "/studio" : null }} />
      <Tabs.Screen name="account" options={{ title: "Account" }} />
    </Tabs>
  );
}
