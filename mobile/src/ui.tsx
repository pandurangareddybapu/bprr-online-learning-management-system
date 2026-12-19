import { ActivityIndicator, Pressable, StyleSheet, Text, View, type PressableProps, type ViewStyle } from "react-native";
import type { ReactNode } from "react";

export const colors = { brand: "#2453e0", ink: "#0f172a", muted: "#64748b", border: "#e2e8f0", bg: "#f8fafc", danger: "#dc2626", success: "#059669" };

export function Button({ title, onPress, variant = "primary", loading, disabled, style }: { title: string; onPress: PressableProps["onPress"]; variant?: "primary" | "secondary"; loading?: boolean; disabled?: boolean; style?: ViewStyle }) {
  const primary = variant === "primary";
  return (
    <Pressable accessibilityRole="button" accessibilityState={{ disabled: disabled || loading, busy: loading }} onPress={onPress} disabled={disabled || loading}
               style={({ pressed }) => [s.btn, primary ? s.primary : s.secondary, (pressed || disabled) && { opacity: 0.7 }, style]}>
      {loading ? <ActivityIndicator color={primary ? "#fff" : colors.ink} /> : <Text style={[s.btnText, { color: primary ? "#fff" : colors.ink }]}>{title}</Text>}
    </Pressable>
  );
}

export function Card({ children, style }: { children: ReactNode; style?: ViewStyle }) {
  return <View style={[s.card, style]}>{children}</View>;
}

export function Loading() {
  return <View style={s.center}><ActivityIndicator size="large" color={colors.brand} accessibilityLabel="Loading" /></View>;
}

export function Empty({ title, children }: { title: string; children?: ReactNode }) {
  return <View style={s.center}><Text style={s.h2}>{title}</Text>{children}</View>;
}

export function ProgressBar({ value }: { value: number }) {
  return (
    <View accessibilityRole="progressbar" accessibilityValue={{ min: 0, max: 100, now: value }} style={s.track}>
      <View style={[s.fill, { width: `${Math.max(0, Math.min(100, value))}%` }]} />
    </View>
  );
}

export const s = StyleSheet.create({
  screen: { flex: 1, backgroundColor: colors.bg },
  pad: { padding: 16, gap: 12 },
  center: { flex: 1, alignItems: "center", justifyContent: "center", padding: 24, gap: 12 },
  h1: { fontSize: 24, fontWeight: "700", color: colors.ink },
  h2: { fontSize: 18, fontWeight: "600", color: colors.ink },
  body: { fontSize: 15, color: colors.ink, lineHeight: 22 },
  muted: { fontSize: 13, color: colors.muted },
  btn: { minHeight: 48, borderRadius: 10, alignItems: "center", justifyContent: "center", paddingHorizontal: 16 },
  primary: { backgroundColor: colors.brand },
  secondary: { backgroundColor: "#fff", borderWidth: 1, borderColor: colors.border },
  btnText: { fontSize: 16, fontWeight: "600" },
  card: { backgroundColor: "#fff", borderRadius: 12, borderWidth: 1, borderColor: colors.border, padding: 14, gap: 6 },
  input: { minHeight: 44, borderWidth: 1, borderColor: colors.border, borderRadius: 10, paddingHorizontal: 12, backgroundColor: "#fff", fontSize: 16 },
  track: { height: 6, borderRadius: 3, backgroundColor: colors.border },
  fill: { height: 6, borderRadius: 3, backgroundColor: colors.brand },
});
