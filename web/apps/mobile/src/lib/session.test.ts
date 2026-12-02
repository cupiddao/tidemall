import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import {
  SESSION_STORAGE_KEYS,
  clearStoredSession,
  getAccessToken,
  getRefreshToken,
  getSessionExpiresAt,
  getStoredWallet,
  persistSession,
} from "./session";
import { createMemoryStorage } from "./test-support/memoryStorage";

let storage: Storage;
let dispatchEvent: ReturnType<typeof vi.fn>;

beforeEach(() => {
  storage = createMemoryStorage();
  dispatchEvent = vi.fn();
  vi.stubGlobal("localStorage", storage);
  vi.stubGlobal("window", { localStorage: storage, dispatchEvent });
});

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("session storage", () => {
  it("persists access token, refresh token, wallet and expiry", () => {
    persistSession({
      accessToken: "access-token",
      refreshToken: "refresh-token",
      wallet: "0xwallet",
      expiresAt: 1_700_000_000_000,
    });

    expect(getAccessToken()).toBe("access-token");
    expect(getRefreshToken()).toBe("refresh-token");
    expect(getStoredWallet()).toBe("0xwallet");
    expect(getSessionExpiresAt()).toBe(1_700_000_000_000);
    expect(storage.length).toBe(Object.keys(SESSION_STORAGE_KEYS).length);
    expect(dispatchEvent).toHaveBeenCalledTimes(1);
  });

  it("clearStoredSession removes every credential and notifies listeners", () => {
    persistSession({
      accessToken: "access-token",
      refreshToken: "refresh-token",
      wallet: "0xwallet",
      expiresAt: 1_700_000_000_000,
    });
    dispatchEvent.mockClear();

    clearStoredSession();

    expect(getAccessToken()).toBeNull();
    expect(getRefreshToken()).toBeNull();
    expect(getStoredWallet()).toBeNull();
    expect(getSessionExpiresAt()).toBeNull();
    expect(storage.length).toBe(0);
    expect(dispatchEvent).toHaveBeenCalledTimes(1);
  });

  it("ignores a corrupted expiry value", () => {
    storage.setItem(SESSION_STORAGE_KEYS.expiresAt, "not-a-number");
    expect(getSessionExpiresAt()).toBeNull();
  });

  it("does not throw when no browser storage is available", () => {
    vi.unstubAllGlobals();
    expect(() => clearStoredSession()).not.toThrow();
    expect(getAccessToken()).toBeNull();
  });
});
