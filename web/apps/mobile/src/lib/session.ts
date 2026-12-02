import { useEffect, useState } from "react";

/**
 * Storage keys owned by the mobile buyer app. Keep them in one place so that
 * login, logout and the session hooks can never drift apart.
 */
export const SESSION_STORAGE_KEYS = {
  accessToken: "tidemall.accessToken",
  refreshToken: "tidemall.refreshToken",
  wallet: "tidemall.wallet",
  expiresAt: "tidemall.sessionExpiresAt",
} as const;

export const SESSION_EVENT = "tidemall:session";

export interface StoredSession {
  accessToken: string;
  refreshToken: string;
  wallet: string;
  /** Absolute epoch milliseconds of the access token expiry. */
  expiresAt: number;
}

function sessionStorageArea(): Storage | null {
  if (typeof window === "undefined") return null;
  try {
    return window.localStorage;
  } catch {
    // Storage can be unavailable (private mode / blocked cookies). The app then
    // keeps running as an anonymous user instead of crashing.
    return null;
  }
}

function readKey(key: string): string | null {
  return sessionStorageArea()?.getItem(key) ?? null;
}

export function getAccessToken(): string | null {
  return readKey(SESSION_STORAGE_KEYS.accessToken);
}

export function getRefreshToken(): string | null {
  return readKey(SESSION_STORAGE_KEYS.refreshToken);
}

export function getStoredWallet(): string | null {
  return readKey(SESSION_STORAGE_KEYS.wallet);
}

export function getSessionExpiresAt(): number | null {
  const raw = readKey(SESSION_STORAGE_KEYS.expiresAt);
  if (!raw) return null;
  const value = Number(raw);
  return Number.isFinite(value) ? value : null;
}

export function notifySessionChanged(): void {
  if (typeof window === "undefined") return;
  window.dispatchEvent(new Event(SESSION_EVENT));
}

export function persistSession(session: StoredSession): void {
  const storage = sessionStorageArea();
  if (!storage) return;
  storage.setItem(SESSION_STORAGE_KEYS.accessToken, session.accessToken);
  storage.setItem(SESSION_STORAGE_KEYS.refreshToken, session.refreshToken);
  storage.setItem(SESSION_STORAGE_KEYS.wallet, session.wallet);
  storage.setItem(SESSION_STORAGE_KEYS.expiresAt, String(session.expiresAt));
  notifySessionChanged();
}

/**
 * Removes every locally stored credential. This never touches the network and
 * never throws, so callers can use it in a `finally`/logout path unconditionally.
 */
export function clearStoredSession(): void {
  const storage = sessionStorageArea();
  if (storage) {
    for (const key of Object.values(SESSION_STORAGE_KEYS)) {
      storage.removeItem(key);
    }
  }
  notifySessionChanged();
}

export function useSessionToken(): string | null {
  const [token, setToken] = useState<string | null>(() => getAccessToken());

  useEffect(() => {
    const sync = () => setToken(getAccessToken());
    window.addEventListener(SESSION_EVENT, sync);
    window.addEventListener("storage", sync);
    return () => {
      window.removeEventListener(SESSION_EVENT, sync);
      window.removeEventListener("storage", sync);
    };
  }, []);

  return token;
}
