import { afterEach, describe, expect, it, vi } from "vitest";
import { ApiError, createApiClient } from "./api";

function json(body: unknown, status: number): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("createApiClient token refresh", () => {
  it("refreshes once on 401 and retries with the new token", async () => {
    let token = "old-token";
    let refreshCalls = 0;
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(json({ code: "UNAUTHORIZED", message: "authentication required" }, 401))
      .mockResolvedValueOnce(json({ code: "OK", message: null, data: { ok: true } }, 200));
    vi.stubGlobal("fetch", fetchMock);

    const api = createApiClient("/api", () => token, async () => {
      refreshCalls += 1;
      token = "new-token";
      return token;
    });

    await expect(api.get<{ ok: boolean }>("/orders")).resolves.toEqual({ ok: true });
    expect(refreshCalls).toBe(1);
    expect(fetchMock).toHaveBeenCalledTimes(2);
    const retryHeaders = (fetchMock.mock.calls[1]?.[1] as RequestInit).headers as Record<string, string>;
    expect(retryHeaders.Authorization).toBe("Bearer new-token");
  });

  it("shares one refresh across concurrent requests", async () => {
    let token = "old-token";
    let refreshCalls = 0;
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      if (String(input).endsWith("/auth/refresh")) {
        return json({ code: "OK", data: {} }, 200);
      }
      const headers = init?.headers as Record<string, string> | undefined;
      if (headers?.Authorization === "Bearer old-token") {
        return json({ code: "UNAUTHORIZED" }, 401);
      }
      return json({ code: "OK", data: { ok: true } }, 200);
    });
    vi.stubGlobal("fetch", fetchMock);

    const api = createApiClient("/api", () => token, async () => {
      refreshCalls += 1;
      await new Promise((resolve) => setTimeout(resolve, 10));
      token = "new-token";
      return token;
    });

    await Promise.all([api.get("/one"), api.get("/two")]);
    expect(refreshCalls).toBe(1);
  });

  it("does not attempt refresh for auth endpoints", async () => {
    let refreshCalls = 0;
    vi.stubGlobal("fetch", vi.fn().mockResolvedValue(json({ code: "UNAUTHORIZED" }, 401)));
    const api = createApiClient("/api", () => null, async () => {
      refreshCalls += 1;
      return "new-token";
    });

    await expect(api.post("/auth/verify", {})).rejects.toBeInstanceOf(ApiError);
    expect(refreshCalls).toBe(0);
  });
});
