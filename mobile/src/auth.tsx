import * as AuthSession from "expo-auth-session";
import * as SecureStore from "expo-secure-store";
import * as WebBrowser from "expo-web-browser";
import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState, type ReactNode } from "react";
import { config } from "./config";

WebBrowser.maybeCompleteAuthSession();

const STORE_KEY = "lms.auth.v1";

interface Tokens { accessToken: string; refreshToken?: string; idToken?: string; expiresAt: number }

interface AuthState {
  signedIn: boolean;
  ready: boolean;
  signIn: () => Promise<void>;
  signOut: () => Promise<void>;
  getToken: () => Promise<string | null>;
}

const Ctx = createContext<AuthState | null>(null);

/**
 * OAuth 2.0 Authorization Code + PKCE with Keycloak via the system browser (no embedded web views).
 * Tokens are kept in the platform keystore (iOS Keychain / Android Keystore) through expo-secure-store.
 */
export function AuthProvider({ children }: { children: ReactNode }) {
  const discovery = AuthSession.useAutoDiscovery(config.oidcIssuer);
  const redirectUri = AuthSession.makeRedirectUri({ scheme: "lms", path: "auth" });
  const [request, , promptAsync] = AuthSession.useAuthRequest(
    { clientId: config.oidcClientId, redirectUri, scopes: ["openid", "profile", "email", "offline_access"], usePKCE: true },
    discovery,
  );
  const [tokens, setTokens] = useState<Tokens | null>(null);
  const [ready, setReady] = useState(false);
  const refreshing = useRef<Promise<Tokens | null> | null>(null);

  useEffect(() => {
    SecureStore.getItemAsync(STORE_KEY).then((v) => {
      if (v) setTokens(JSON.parse(v));
      setReady(true);
    });
  }, []);

  const persist = useCallback(async (t: Tokens | null) => {
    setTokens(t);
    if (t) await SecureStore.setItemAsync(STORE_KEY, JSON.stringify(t));
    else await SecureStore.deleteItemAsync(STORE_KEY);
  }, []);

  const fromResponse = (r: AuthSession.TokenResponse): Tokens => ({
    accessToken: r.accessToken, refreshToken: r.refreshToken, idToken: r.idToken,
    expiresAt: Date.now() + (r.expiresIn ?? 300) * 1000,
  });

  const signIn = useCallback(async () => {
    if (!request || !discovery) return;
    const result = await promptAsync();
    if (result.type !== "success") return;
    const tr = await AuthSession.exchangeCodeAsync(
      { clientId: config.oidcClientId, code: result.params.code, redirectUri, extraParams: { code_verifier: request.codeVerifier ?? "" } },
      discovery,
    );
    await persist(fromResponse(tr));
  }, [request, discovery, promptAsync, redirectUri, persist]);

  const signOut = useCallback(async () => {
    if (tokens?.refreshToken && discovery?.revocationEndpoint) {
      await AuthSession.revokeAsync({ clientId: config.oidcClientId, token: tokens.refreshToken }, discovery).catch(() => undefined);
    }
    await persist(null);
  }, [tokens, discovery, persist]);

  const getToken = useCallback(async () => {
    if (!tokens) return null;
    if (tokens.expiresAt - Date.now() > 30_000) return tokens.accessToken;
    if (!tokens.refreshToken || !discovery) return null;
    refreshing.current ??= AuthSession.refreshAsync({ clientId: config.oidcClientId, refreshToken: tokens.refreshToken }, discovery)
      .then(async (r) => { const t = fromResponse(r); t.refreshToken ??= tokens.refreshToken; await persist(t); return t; })
      .catch(async () => { await persist(null); return null; })
      .finally(() => { refreshing.current = null; });
    return (await refreshing.current)?.accessToken ?? null;
  }, [tokens, discovery, persist]);

  const value = useMemo(() => ({ signedIn: !!tokens, ready, signIn, signOut, getToken }), [tokens, ready, signIn, signOut, getToken]);
  return <Ctx.Provider value={value}>{children}</Ctx.Provider>;
}

export function useAuth() {
  const c = useContext(Ctx);
  if (!c) throw new Error("useAuth outside AuthProvider");
  return c;
}
