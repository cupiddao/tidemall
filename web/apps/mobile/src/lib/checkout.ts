import {
  newIdempotencyKey,
  type Address,
  type CheckoutSource,
  type OrderLine,
} from "./shop";

/**
 * Checkout idempotency.
 *
 * `POST /orders` is deduplicated by the `Idempotency-Key` header together with
 * `(buyer_id, idempotency_key)` on the server (24h). The key therefore has to be
 * owned by the checkout page and reused for every retry of the *same* order
 * content — otherwise a timeout retry or a double tap creates a second order.
 *
 * Keys are kept in `sessionStorage` (per tab, survives a reload, dies with the
 * tab) so a reload during a flaky network also retries with the same key.
 * Rotation rules:
 *  - content change   -> different signature -> new key (automatic);
 *  - explicit success -> `completeCheckoutAttempt` drops the key;
 *  - explicit abandon -> `abandonCheckoutAttempt` drops the key;
 *  - failures keep the key, so the next submit is a safe retry.
 */
export const CHECKOUT_IDEMPOTENCY_STORAGE_KEY = "tidemall.checkout.idempotency";

/** Server-side dedupe window is 24h; do not reuse a key after that. */
export const CHECKOUT_IDEMPOTENCY_TTL_MS = 24 * 60 * 60 * 1000;

const MAX_STORED_ATTEMPTS = 5;

export interface CheckoutDraft {
  lines: OrderLine[];
  address: Address;
  buyerNote?: string;
  couponCode?: string;
  source: CheckoutSource;
}

export interface CheckoutKeyOptions {
  /** Storage override for tests; omit to use `window.sessionStorage`. */
  storage?: Storage | null;
  now?: () => number;
  generateKey?: () => string;
  ttlMs?: number;
  maxEntries?: number;
}

interface StoredAttempt {
  signature: string;
  key: string;
  createdAt: number;
}

interface StoredState {
  version: 1;
  attempts: StoredAttempt[];
}

function defaultStorage(): Storage | null {
  if (typeof window === "undefined") return null;
  try {
    return window.sessionStorage;
  } catch {
    // Storage can be blocked (private mode / cookie settings); checkout still
    // works, it just falls back to a per-submit key.
    return null;
  }
}

function resolveStorage(options: CheckoutKeyOptions): Storage | null {
  return "storage" in options ? options.storage ?? null : defaultStorage();
}

function isStoredAttempt(value: unknown): value is StoredAttempt {
  if (!value || typeof value !== "object") return false;
  const attempt = value as Partial<StoredAttempt>;
  return typeof attempt.signature === "string"
    && typeof attempt.key === "string"
    && typeof attempt.createdAt === "number";
}

function readState(storage: Storage | null): StoredState {
  if (!storage) return { version: 1, attempts: [] };
  try {
    const raw = storage.getItem(CHECKOUT_IDEMPOTENCY_STORAGE_KEY);
    if (!raw) return { version: 1, attempts: [] };
    const parsed = JSON.parse(raw) as Partial<StoredState> | null;
    const attempts = Array.isArray(parsed?.attempts) ? parsed.attempts.filter(isStoredAttempt) : [];
    return { version: 1, attempts };
  } catch {
    return { version: 1, attempts: [] };
  }
}

function writeState(storage: Storage | null, attempts: StoredAttempt[]): void {
  if (!storage) return;
  try {
    if (!attempts.length) {
      storage.removeItem(CHECKOUT_IDEMPOTENCY_STORAGE_KEY);
      return;
    }
    const state: StoredState = { version: 1, attempts };
    storage.setItem(CHECKOUT_IDEMPOTENCY_STORAGE_KEY, JSON.stringify(state));
  } catch {
    // Quota / blocked storage: the checkout component still keeps the key in a
    // ref for the lifetime of the page, so retries within the page stay safe.
  }
}

function prune(attempts: StoredAttempt[], now: number, ttlMs: number): StoredAttempt[] {
  return attempts.filter((attempt) => now - attempt.createdAt < ttlMs);
}

/**
 * Canonical fingerprint of everything that shapes the order body. Two drafts
 * with the same signature are the same order and must share one idempotency
 * key; any change (line, qty, address, note, coupon, source) yields a new one.
 */
export function computeCheckoutSignature(draft: CheckoutDraft): string {
  const quantities = new Map<string, number>();
  for (const line of draft.lines ?? []) {
    const qty = Math.trunc(line.qty);
    if (!line.skuId || !Number.isFinite(qty) || qty <= 0) continue;
    quantities.set(line.skuId, (quantities.get(line.skuId) ?? 0) + qty);
  }
  const lines = [...quantities.entries()]
    .map(([skuId, qty]) => ({ skuId, qty }))
    .sort((left, right) => (left.skuId < right.skuId ? -1 : left.skuId > right.skuId ? 1 : 0));

  return JSON.stringify({
    version: 1,
    source: draft.source,
    lines,
    address: {
      receiverName: draft.address.receiverName.trim(),
      phone: draft.address.phone.trim(),
      detail: draft.address.detail.trim(),
    },
    buyerNote: draft.buyerNote?.trim() ?? "",
    couponCode: draft.couponCode?.trim() ?? "",
  });
}

/**
 * Returns the idempotency key to use for `signature`, reusing the stored key
 * when the same draft is retried within the dedupe window.
 */
export function acquireCheckoutKey(signature: string, options: CheckoutKeyOptions = {}): string {
  const storage = resolveStorage(options);
  const now = options.now?.() ?? Date.now();
  const ttlMs = options.ttlMs ?? CHECKOUT_IDEMPOTENCY_TTL_MS;
  const maxEntries = options.maxEntries ?? MAX_STORED_ATTEMPTS;

  const state = readState(storage);
  const live = prune(state.attempts, now, ttlMs);
  const existing = live.find((attempt) => attempt.signature === signature);
  if (existing) {
    if (live.length !== state.attempts.length) writeState(storage, live);
    return existing.key;
  }

  const key = options.generateKey?.() ?? newIdempotencyKey();
  const attempts = [
    ...live.filter((attempt) => attempt.signature !== signature),
    { signature, key, createdAt: now },
  ].slice(-maxEntries);
  writeState(storage, attempts);
  return key;
}

/** Drops the stored key for `signature` (or every key when omitted). */
function releaseCheckoutKey(signature: string | undefined, options: CheckoutKeyOptions): void {
  const storage = resolveStorage(options);
  const state = readState(storage);
  if (!state.attempts.length) return;
  const attempts = signature === undefined
    ? []
    : state.attempts.filter((attempt) => attempt.signature !== signature);
  writeState(storage, attempts);
}

/**
 * Call after the order was created. The next checkout with identical content
 * is a *new* order and must get a fresh key.
 */
export function completeCheckoutAttempt(signature: string, options: CheckoutKeyOptions = {}): void {
  releaseCheckoutKey(signature, options);
}

/**
 * Call when the user explicitly gives up on the current draft (e.g. "放弃本次
 * 提交，重新生成订单号"). Failures must NOT call this.
 */
export function abandonCheckoutAttempt(
  signature: string | undefined,
  options: CheckoutKeyOptions = {},
): void {
  releaseCheckoutKey(signature, options);
}

/** Reads the stored key without creating one (diagnostics / tests). */
export function peekCheckoutKey(
  signature: string,
  options: CheckoutKeyOptions = {},
): string | null {
  const now = options.now?.() ?? Date.now();
  const ttlMs = options.ttlMs ?? CHECKOUT_IDEMPOTENCY_TTL_MS;
  const state = readState(resolveStorage(options));
  return prune(state.attempts, now, ttlMs).find((attempt) => attempt.signature === signature)?.key ?? null;
}

export interface SubmissionLockResult<T> {
  /** `false` when another submission was already in flight and this call was ignored. */
  started: boolean;
  value?: T;
}

export interface SubmissionLock {
  readonly pending: boolean;
  /**
   * Runs `task` at most once at a time. The check happens synchronously, so a
   * double tap / double `onClick` in the same tick cannot start two orders.
   * The lock is released when the task settles (including failures), so the
   * user can retry.
   */
  run<T>(task: () => Promise<T>): Promise<SubmissionLockResult<T>>;
}

export function createSubmissionLock(): SubmissionLock {
  let pending = false;
  return {
    get pending() {
      return pending;
    },
    async run<T>(task: () => Promise<T>): Promise<SubmissionLockResult<T>> {
      if (pending) return { started: false };
      pending = true;
      try {
        return { started: true, value: await task() };
      } finally {
        pending = false;
      }
    },
  };
}
