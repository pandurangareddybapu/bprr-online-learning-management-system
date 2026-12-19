import * as Device from "expo-device";
import * as Notifications from "expo-notifications";
import Constants from "expo-constants";
import { Platform } from "react-native";
import type { ApiClient } from "@lms/api-client";

/** Registers the device for Expo push (FCM/APNs). Silently skipped on simulators or without an EAS project id. */
export async function registerForPush(api: ApiClient) {
  if (!Device.isDevice) return;
  const projectId = Constants.expoConfig?.extra?.eas?.projectId as string | undefined;
  if (!projectId) return;
  const { status } = await Notifications.requestPermissionsAsync();
  if (status !== "granted") return;
  if (Platform.OS === "android") {
    await Notifications.setNotificationChannelAsync("default", { name: "default", importance: Notifications.AndroidImportance.DEFAULT });
  }
  const token = (await Notifications.getExpoPushTokenAsync({ projectId })).data;
  await api.me.registerDevice(token, Platform.OS === "ios" ? "ios" : "android");
}
