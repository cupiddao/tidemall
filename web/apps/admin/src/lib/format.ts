import { formatUsdt } from "@tidemall/shared";

/** Minor-unit amounts may arrive as number, string (big minor values) or bigint. */
export type MinorValue = number | string | bigint | null | undefined;

/**
 * Normalises an untrusted minor amount into bigint.
 * Returns null when the value is absent or not numeric so callers can render a placeholder
 * instead of `0.00`, which would be a dangerous default for financial data.
 */
export function toMinor(value: MinorValue): bigint | null {
  if (value === null || value === undefined) return null;
  if (typeof value === "bigint") return value;
  if (typeof value === "number") {
    return Number.isFinite(value) ? BigInt(Math.trunc(value)) : null;
  }
  const text = value.trim();
  if (!text) return null;
  if (/^-?\d+$/.test(text)) return BigInt(text);
  const parsed = Number(text);
  return Number.isFinite(parsed) ? BigInt(Math.trunc(parsed)) : null;
}

/** Formats a 6-decimal minor amount (number | string | bigint) as USDT, e.g. "$12.90". */
export function formatMinor(value: MinorValue): string {
  const minor = toMinor(value);
  return minor === null ? "-" : formatUsdt(minor);
}

export function formatDateTime(value?: string | null): string {
  if (!value) return "-";
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return value;
  return date.toLocaleString("zh-CN", { hour12: false });
}

export function formatDate(value?: string | null): string {
  if (!value) return "-";
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return value;
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, "0")}-${String(date.getDate()).padStart(2, "0")}`;
}

const BSC_MAINNET_ID = 56;

/** BscScan explorer link for a transaction hash. */
export function txUrl(hash: string, chainId?: number | null): string {
  const host = chainId === BSC_MAINNET_ID ? "https://bscscan.com" : "https://testnet.bscscan.com";
  return `${host}/tx/${hash}`;
}

export function shortHash(hash?: string | null): string {
  if (!hash) return "";
  return hash.length <= 18 ? hash : `${hash.slice(0, 10)}…${hash.slice(-6)}`;
}

/** Yesterday as YYYY-MM-DD, the default reconciliation date. */
export function yesterday(): string {
  return formatDate(new Date(Date.now() - 24 * 60 * 60 * 1000).toISOString());
}
