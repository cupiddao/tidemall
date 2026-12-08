import { useEffect, useState } from "react";

/**
 * Storage keys owned by the mobile buyer app. Keep them in one place so that
 * login, logout and the session hooks can never drift apart.
 */
export const SESSION_STORAGE_KEYS = {
  accessToken: "tidemall.accessToken",
  refreshToken: "tidemall.refreshToken",
  wallet: "tidemall.wallet",
  nickname: "tidemall.nickname",
  userNo: "tidemall.userNo",
  mustChangePassword: "tidemall.mustChangePassword",
  expiresAt: "tidemall.sessionExpiresAt",
} as const;

export const SESSION_EVENT = "tidemall:session";

export interface StoredSession {
  accessToken: string;
  refreshToken: string;
  /** Wallet address of wallet-signature users; `null` for password-only accounts. */
  wallet: string | null;
  /** Display name of password accounts; `null` when the user never set one. */
  nickname: string | null;
  /** 对外递增用户 ID（从 20000 开始）。 */
  userNo?: number | null;
  /** 后台强制改密标记：true 时登录后必须先改密码。 */
  mustChangePassword?: boolean;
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

export function getStoredNickname(): string | null {
  return readKey(SESSION_STORAGE_KEYS.nickname);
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
  // Password-only accounts have no wallet, so a stale address from a previous
  // wallet session must be removed instead of kept around.
  if (session.wallet) {
    storage.setItem(SESSION_STORAGE_KEYS.wallet, session.wallet);
  } else {
    storage.removeItem(SESSION_STORAGE_KEYS.wallet);
  }
  if (session.nickname) {
    storage.setItem(SESSION_STORAGE_KEYS.nickname, session.nickname);
  } else {
    storage.removeItem(SESSION_STORAGE_KEYS.nickname);
  }
  if (session.userNo) {
    storage.setItem(SESSION_STORAGE_KEYS.userNo, String(session.userNo));
  } else {
    storage.removeItem(SESSION_STORAGE_KEYS.userNo);
  }
  if (session.mustChangePassword) {
    storage.setItem(SESSION_STORAGE_KEYS.mustChangePassword, "1");
  } else {
    storage.removeItem(SESSION_STORAGE_KEYS.mustChangePassword);
  }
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

/**
 * Subscribes a component to one locally stored session value, re-reading it
 * whenever the session changes (login, logout, another tab).
 */
function useStoredValue(read: () => string | null): string | null {
  const [value, setValue] = useState<string | null>(() => read());

  useEffect(() => {
    const sync = () => setValue(read());
    window.addEventListener(SESSION_EVENT, sync);
    window.addEventListener("storage", sync);
    return () => {
      window.removeEventListener(SESSION_EVENT, sync);
      window.removeEventListener("storage", sync);
    };
  }, [read]);

  return value;
}

export function useSessionToken(): string | null {
  return useStoredValue(getAccessToken);
}

export function useSessionNickname(): string | null {
  return useStoredValue(getStoredNickname);
}

export function isPasswordChangeRequired(): boolean {
  const storage = sessionStorageArea();
  return storage?.getItem(SESSION_STORAGE_KEYS.mustChangePassword) === "1";
}

export function clearPasswordChangeFlag(): void {
  const storage = sessionStorageArea();
  storage?.removeItem(SESSION_STORAGE_KEYS.mustChangePassword);
  notifySessionChanged();
}


export function useSessionUserNo(): number | null {
  const raw = useStoredValue(() => readKey(SESSION_STORAGE_KEYS.userNo));
  const value = raw ? Number(raw) : NaN;
  return Number.isFinite(value) ? value : null;
}
