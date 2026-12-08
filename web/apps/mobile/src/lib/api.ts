import { createApiClient } from "@tidemall/shared";
import { normalizeInviteCode } from "./referral";
import { clearStoredSession, getAccessToken, getRefreshToken, persistSession } from "./session";

const baseUrl = import.meta.env.VITE_API_BASE_URL ?? "/api/app/v1";

let refreshInFlight: Promise<string | null> | null = null;

async function doRefresh(): Promise<string | null> {
  const refreshToken = getRefreshToken();
  if (!refreshToken) {
    clearStoredSession();
    return null;
  }
  try {
    const response = await fetch(`${baseUrl}/auth/refresh`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ refreshToken, deviceId: "web" }),
    });
    const payload = (await response.json()) as {
      code: string;
      data?: Session;
    };
    if (!response.ok || payload.code !== "OK" || !payload.data) {
      clearStoredSession();
      return null;
    }
    const session = payload.data;
    persistSession({
      accessToken: session.accessToken,
      refreshToken: session.refreshToken,
      wallet: session.user.wallet,
      nickname: session.user.nickname,
      userNo: session.user.userNo ?? null,
      mustChangePassword: Boolean(session.mustChangePassword),
      expiresAt: Date.now() + session.expiresInSeconds * 1000,
    });
    return session.accessToken;
  } catch {
    clearStoredSession();
    return null;
  }
}

export function refreshAccessToken(): Promise<string | null> {
  if (!refreshInFlight) {
    refreshInFlight = doRefresh().finally(() => {
      refreshInFlight = null;
    });
  }
  return refreshInFlight;
}

export const api = createApiClient(baseUrl, getAccessToken, refreshAccessToken);

export interface Session {
  accessToken: string;
  refreshToken: string;
  expiresInSeconds: number;
  user: {
    id: string;
    /** 对外递增用户 ID（从 20000 开始）。 */
    userNo?: number | null;
    /** `null` for accounts registered with username/password only. */
    wallet: string | null;
    nickname: string | null;
    roles: string[];
  };
  /** 后台重置密码/强制改密后为 true，需先改密码。 */
  mustChangePassword?: boolean;
}

/** POST /auth/login — 账号密码登录（匿名接口）。调用方负责 `saveSession`。 */
export function loginWithPassword(username: string, password: string): Promise<Session> {
  return api.post<Session>("/auth/login", { username, password, deviceId: "web" });
}

/**
 * POST /auth/register — 账号密码注册（匿名接口）。调用方负责 `saveSession`。
 * `inviteCode` 为可选的邀请人邀请码：归一化后非空才随请求发送，后端据此绑定上级。
 */
export function registerAccount(
  username: string,
  password: string,
  nickname?: string,
  inviteCode?: string,
): Promise<Session> {
  const body: Record<string, string> = { username, password, deviceId: "web" };
  const trimmedNickname = nickname?.trim();
  if (trimmedNickname) body.nickname = trimmedNickname;
  const normalizedInviteCode = normalizeInviteCode(inviteCode ?? "");
  if (normalizedInviteCode) body.inviteCode = normalizedInviteCode;
  return api.post<Session>("/auth/register", body);
}

/** PUT /auth/password — 修改登录密码（校验原密码）。 */
export function changeLoginPassword(oldPassword: string, newPassword: string): Promise<void> {
  return api.put<void>("/auth/password", { oldPassword, newPassword });
}

/** POST /auth/logout — revokes the refresh token server-side (idempotent). */
export function logout(refreshToken: string): Promise<void> {
  return api.post<void>("/auth/logout", { refreshToken });
}

export function saveSession(session: Session): void {
  persistSession({
    accessToken: session.accessToken,
    refreshToken: session.refreshToken,
    wallet: session.user.wallet,
    nickname: session.user.nickname,
    userNo: session.user.userNo ?? null,
    mustChangePassword: Boolean(session.mustChangePassword),
    expiresAt: Date.now() + session.expiresInSeconds * 1000,
  });
}

/** @deprecated use `clearStoredSession` from `lib/session`. */
export function clearSession(): void {
  clearStoredSession();
}
