import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { SESSION_STORAGE_KEYS, getAccessToken, persistSession } from "../lib/session";
import { createMemoryStorage } from "../lib/test-support/memoryStorage";
import { performSignOut } from "./signOut";

const fetchMock = vi.fn<(input: RequestInfo | URL, init?: RequestInit) => Promise<Response>>();

function okResponse(): Response {
  return new Response(JSON.stringify({ code: "OK", message: null, data: null, traceId: null }), {
    status: 200,
    headers: { "Content-Type": "application/json" },
  });
}

let storage: Storage;

beforeEach(() => {
  storage = createMemoryStorage();
  vi.stubGlobal("localStorage", storage);
  vi.stubGlobal("window", { localStorage: storage, dispatchEvent: vi.fn() });
  vi.stubGlobal("fetch", fetchMock);
  fetchMock.mockReset();

  persistSession({
    accessToken: "access-token",
    refreshToken: "refresh-token",
    wallet: "0xwallet",
    nickname: null,
    expiresAt: Date.now() + 60_000,
  });
});

afterEach(() => {
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

describe("performSignOut", () => {
  it("revokes the refresh token, clears local credentials and never logs tokens", async () => {
    fetchMock.mockResolvedValue(okResponse());
    const consoleLog = vi.spyOn(console, "log");

    const result = await performSignOut();

    expect(result.remoteRevoked).toBe(true);
    expect(getAccessToken()).toBeNull();
    expect(storage.getItem(SESSION_STORAGE_KEYS.refreshToken)).toBeNull();
    expect(storage.getItem(SESSION_STORAGE_KEYS.wallet)).toBeNull();
    expect(storage.getItem(SESSION_STORAGE_KEYS.expiresAt)).toBeNull();

    expect(fetchMock).toHaveBeenCalledTimes(1);
    const [url, init] = fetchMock.mock.calls[0];
    expect(String(url)).toBe("/api/app/v1/auth/logout");
    expect(init?.method).toBe("POST");
    expect(init?.body).toBe(JSON.stringify({ refreshToken: "refresh-token" }));
    const headers = init?.headers as Record<string, string>;
    expect(headers.Authorization).toBe("Bearer access-token");

    expect(consoleLog).not.toHaveBeenCalled();
  });

  it("still clears local credentials when the logout request fails", async () => {
    fetchMock.mockRejectedValue(new Error("network down"));

    const result = await performSignOut();

    expect(result.remoteRevoked).toBe(false);
    expect(getAccessToken()).toBeNull();
    expect(storage.getItem(SESSION_STORAGE_KEYS.refreshToken)).toBeNull();
    expect(storage.getItem(SESSION_STORAGE_KEYS.wallet)).toBeNull();
  });

  it("still clears local credentials when the wallet disconnect rejects", async () => {
    fetchMock.mockResolvedValue(okResponse());
    const clearCache = vi.fn();

    const result = await performSignOut({
      disconnectWallet: () => Promise.reject(new Error("user rejected")),
      clearCache,
    });

    expect(result.remoteRevoked).toBe(true);
    expect(clearCache).toHaveBeenCalledTimes(1);
    expect(getAccessToken()).toBeNull();
    expect(storage.length).toBe(0);
  });
});
