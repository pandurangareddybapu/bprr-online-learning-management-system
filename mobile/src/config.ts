import Constants from "expo-constants";

type Extra = { apiUrl: string; webUrl: string; oidcIssuer: string; oidcClientId: string };
const extra = (Constants.expoConfig?.extra ?? {}) as Partial<Extra>;

/** EXPO_PUBLIC_* environment variables override app.json defaults per build profile. */
export const config: Extra = {
  apiUrl: process.env.EXPO_PUBLIC_API_URL ?? extra.apiUrl ?? "http://localhost:8080",
  webUrl: process.env.EXPO_PUBLIC_WEB_URL ?? extra.webUrl ?? "http://localhost:3000",
  oidcIssuer: process.env.EXPO_PUBLIC_OIDC_ISSUER ?? extra.oidcIssuer ?? "http://localhost:8180/realms/lms",
  oidcClientId: process.env.EXPO_PUBLIC_OIDC_CLIENT_ID ?? extra.oidcClientId ?? "lms-mobile",
};
