import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import {
  SESSION_STORAGE_KEYS,
  clearStoredSession,
  getAccessToken,
  getRefreshToken,
  getSessionExpiresAt,
  getStoredNickname,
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
  it("persists access token, refresh token, wallet, nickname and expiry", () => {
    persistSession({
      accessToken: "access-token",
      refreshToken: "refresh-token",
      wallet: "0xwallet",
      nickname: "Alice",
      expiresAt: 1_700_000_000_000,
    });

    expect(getAccessToken()).toBe("access-token");
    expect(getRefreshToken()).toBe("refresh-token");
    expect(getStoredWallet()).toBe("0xwallet");
    expect(getStoredNickname()).toBe("Alice");
    expect(getSessionExpiresAt()).toBe(1_700_000_000_000);
    expect(storage.length).toBe(Object.keys(SESSION_STORAGE_KEYS).length);
    expect(dispatchEvent).toHaveBeenCalledTimes(1);
  });

  it("drops wallet and nickname keys for a password-only account", () => {
    // A wallet session may have existed before; switching to a password-only
    // account must not leak the old address into the profile page.
    storage.setItem(SESSION_STORAGE_KEYS.wallet, "0xstale");
    storage.setItem(SESSION_STORAGE_KEYS.nickname, "stale");

    persistSession({
      accessToken: "access-token",
      refreshToken: "refresh-token",
      wallet: null,
      nickname: null,
      expiresAt: 1_700_000_000_000,
    });

    expect(getStoredWallet()).toBeNull();
    expect(getStoredNickname()).toBeNull();
    expect(getAccessToken()).toBe("access-token");
    expect(storage.length).toBe(3);
  });

  it("clearStoredSession removes every credential and notifies listeners", () => {
    persistSession({
      accessToken: "access-token",
      refreshToken: "refresh-token",
      wallet: "0xwallet",
      nickname: "Alice",
      expiresAt: 1_700_000_000_000,
    });
    dispatchEvent.mockClear();

    clearStoredSession();

    expect(getAccessToken()).toBeNull();
    expect(getRefreshToken()).toBeNull();
    expect(getStoredWallet()).toBeNull();
    expect(getStoredNickname()).toBeNull();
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
