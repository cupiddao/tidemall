import { privateKeyToAccount } from "viem/accounts";

const DEFAULT_KEY = "0xac0974bec39a17e36ba4a6b4d238ff944bacb478cbed5efcae784d7bf4f2ff80";

interface Envelope<T> {
  code: string;
  message: string | null;
  data: T;
}

interface Nonce {
  nonce: string;
  message: string;
}

interface Session {
  accessToken: string;
  refreshToken: string;
  user: { wallet: string };
}

export function e2eAccount(privateKey: string = process.env.E2E_PRIVATE_KEY ?? DEFAULT_KEY) {
  return privateKeyToAccount(privateKey as `0x${string}`);
}

async function post<T>(url: string, body: unknown): Promise<T> {
  const response = await fetch(url, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify(body),
  });
  const payload = (await response.json()) as Envelope<T>;
  if (!response.ok || payload.code !== "OK") {
    throw new Error(`${url} failed: ${payload.code} ${payload.message ?? ""}`);
  }
  return payload.data;
}

export async function login(
  apiBase: string,
  chainId: number,
  privateKey?: string,
): Promise<Session> {
  const account = e2eAccount(privateKey);
  const nonce = await post<Nonce>(`${apiBase}/auth/nonce`, {
    address: account.address,
    chainId,
  });
  const signature = await account.signMessage({ message: nonce.message });
  return post<Session>(`${apiBase}/auth/verify`, {
    address: account.address,
    chainId,
    signature,
    nonce: nonce.nonce,
    deviceId: "playwright",
  });
}
