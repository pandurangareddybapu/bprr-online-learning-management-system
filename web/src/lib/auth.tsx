"use client";

import { UserManager, WebStorageStateStore, type User } from "oidc-client-ts";
import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from "react";
import { config } from "./config";

/**
 * OAuth 2.0 Authorization Code + PKCE against Keycloak. Tokens stay in sessionStorage (cleared with the tab) and are
 * refreshed silently with the refresh token. MFA, password policy and social login are configured in Keycloak.
 */
let manager: UserManager | null = null;
export function userManager() {
  if (!manager && typeof window !== "undefined") {
    manager = new UserManager({
      authority: config.oidcIssuer,
      client_id: config.oidcClientId,
      redirect_uri: `${window.location.origin}/auth/callback`,
      post_logout_redirect_uri: window.location.origin,
      response_type: "code",
      scope: "openid profile email",
      automaticSilentRenew: true,
      userStore: new WebStorageStateStore({ store: window.sessionStorage }),
    });
  }
  return manager;
}

interface AuthState {
  user: User | null;
  ready: boolean;
  login: (returnTo?: string) => Promise<void>;
  register: (returnTo?: string) => Promise<void>;
  logout: () => Promise<void>;
  getToken: () => Promise<string | null>;
}

const AuthContext = createContext<AuthState | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(null);
  const [ready, setReady] = useState(false);

  useEffect(() => {
    const um = userManager()!;
    um.getUser().then((u) => {
      setUser(u && !u.expired ? u : null);
      setReady(true);
    });
    const loaded = (u: User) => setUser(u);
    const unloaded = () => setUser(null);
    um.events.addUserLoaded(loaded);
    um.events.addUserUnloaded(unloaded);
    um.events.addSilentRenewError(unloaded);
    return () => {
      um.events.removeUserLoaded(loaded);
      um.events.removeUserUnloaded(unloaded);
      um.events.removeSilentRenewError(unloaded);
    };
  }, []);

  const login = useCallback(async (returnTo?: string) => {
    await userManager()!.signinRedirect({ state: { returnTo: returnTo ?? window.location.pathname + window.location.search } });
  }, []);
  const register = useCallback(async (returnTo?: string) => {
    await userManager()!.signinRedirect({ state: { returnTo: returnTo ?? "/" }, extraQueryParams: { kc_action: "register" } });
  }, []);
  const logout = useCallback(async () => {
    await userManager()!.signoutRedirect();
  }, []);
  const getToken = useCallback(async () => {
    const u = await userManager()!.getUser();
    if (!u) return null;
    if (u.expires_in !== undefined && u.expires_in < 30) {
      try {
        return (await userManager()!.signinSilent())?.access_token ?? null;
      } catch {
        return null;
      }
    }
    return u.access_token;
  }, []);

  const value = useMemo(() => ({ user, ready, login, register, logout, getToken }), [user, ready, login, register, logout, getToken]);
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error("useAuth must be used within AuthProvider");
  return ctx;
}
