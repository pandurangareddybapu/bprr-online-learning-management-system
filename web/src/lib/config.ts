export const config = {
  apiUrl: process.env.NEXT_PUBLIC_API_URL ?? "http://localhost:8080",
  internalApiUrl: process.env.INTERNAL_API_URL ?? process.env.NEXT_PUBLIC_API_URL ?? "http://localhost:8080",
  oidcIssuer: process.env.NEXT_PUBLIC_OIDC_ISSUER ?? "http://localhost:8180/realms/lms",
  oidcClientId: process.env.NEXT_PUBLIC_OIDC_CLIENT_ID ?? "lms-web",
  siteName: process.env.NEXT_PUBLIC_SITE_NAME ?? "Vidyalaya",
};
