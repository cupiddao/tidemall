const USDT_DECIMALS = 6;
const MIN_FRACTION_DIGITS = 2;

/** Formats a 6-decimal minor amount as USDT with thousands separators: 12900000 -> "$12.90". */
export function formatUsdt(minor: number | bigint): string {
  const value = typeof minor === "bigint" ? minor : BigInt(Math.trunc(minor));
  const negative = value < 0n;
  const abs = negative ? -value : value;
  const whole = abs / 1_000_000n;
  const rawFraction = (abs % 1_000_000n).toString().padStart(USDT_DECIMALS, "0");
  let fraction = rawFraction.replace(/0+$/, "");
  if (fraction.length < MIN_FRACTION_DIGITS) {
    fraction = fraction.padEnd(MIN_FRACTION_DIGITS, "0");
  }
  const wholeText = whole.toString().replace(/\B(?=(\d{3})+(?!\d))/g, ",");
  return `${negative ? "-" : ""}$${wholeText}.${fraction}`;
}

export function shortenAddress(address?: string | null): string {
  if (!address) return "";
  return `${address.slice(0, 6)}…${address.slice(-4)}`;
}

export function countdown(expiresAt: string, now: Date = new Date()): string {
  const remainingMs = new Date(expiresAt).getTime() - now.getTime();
  if (remainingMs <= 0) return "00:00";
  const totalSeconds = Math.floor(remainingMs / 1000);
  const minutes = Math.floor(totalSeconds / 60).toString().padStart(2, "0");
  const seconds = (totalSeconds % 60).toString().padStart(2, "0");
  return `${minutes}:${seconds}`;
}
