export interface ApiEnvelope<T> {
  code: string;
  message: string | null;
  data: T;
  traceId: string | null;
}

export class ApiError extends Error {
  constructor(
    readonly code: string,
    message: string,
    readonly status: number,
  ) {
    super(message);
  }
}

export type AccessTokenRefresher = () => Promise<string | null>;

export function createApiClient(baseUrl: string, getToken: () => string | null = () => null,
                                refreshAccessToken?: AccessTokenRefresher) {
  let refreshing: Promise<string | null> | null = null;

  function refreshOnce(): Promise<string | null> {
    if (!refreshAccessToken) return Promise.resolve(null);
    if (!refreshing) {
      refreshing = refreshAccessToken().finally(() => {
        refreshing = null;
      });
    }
    return refreshing;
  }

  async function execute(path: string, init: RequestInit, retry: boolean): Promise<Response> {
    const token = getToken();
    const response = await fetch(`${baseUrl}${path}`, {
      ...init,
      headers: {
        "Content-Type": "application/json",
        ...(token ? { Authorization: `Bearer ${token}` } : {}),
        ...init.headers,
      },
    });
    if (response.status === 401 && retry && !path.startsWith("/auth/")) {
      const nextToken = await refreshOnce();
      if (nextToken) {
        return execute(path, init, false);
      }
    }
    return response;
  }

  async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
    const response = await execute(path, init, true);
    const body = (await response.json()) as ApiEnvelope<T>;
    if (!response.ok || body.code !== "OK") {
      throw new ApiError(body.code, body.message ?? "request failed", response.status);
    }
    return body.data;
  }

  return {
    get: <T>(path: string) => request<T>(path),
    post: <T>(path: string, body?: unknown, idempotencyKey?: string) =>
      request<T>(path, {
        method: "POST",
        body: body === undefined ? undefined : JSON.stringify(body),
        headers: idempotencyKey ? { "Idempotency-Key": idempotencyKey } : {},
      }),
    put: <T>(path: string, body?: unknown) =>
      request<T>(path, {
        method: "PUT",
        body: body === undefined ? undefined : JSON.stringify(body),
      }),
    delete: <T>(path: string) => request<T>(path, { method: "DELETE" }),
  };
}
