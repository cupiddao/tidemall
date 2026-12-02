import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { createMemoryStorage } from "./test-support/memoryStorage";
import {
  CHECKOUT_IDEMPOTENCY_STORAGE_KEY,
  CHECKOUT_IDEMPOTENCY_TTL_MS,
  abandonCheckoutAttempt,
  acquireCheckoutKey,
  completeCheckoutAttempt,
  computeCheckoutSignature,
  createSubmissionLock,
  peekCheckoutKey,
  type CheckoutDraft,
} from "./checkout";

function makeDraft(overrides: Partial<CheckoutDraft> = {}): CheckoutDraft {
  return {
    lines: [{ skuId: "sku-1", qty: 1 }],
    address: { receiverName: "张三", phone: "13800000000", detail: "上海市浦东新区 1 号" },
    buyerNote: undefined,
    couponCode: undefined,
    source: "cart",
    ...overrides,
  };
}

let storage: Storage;
let keySeq: number;

function options(extra: Record<string, unknown> = {}) {
  return {
    storage,
    generateKey: () => `key-${++keySeq}`,
    ...extra,
  };
}

beforeEach(() => {
  storage = createMemoryStorage();
  keySeq = 0;
});

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("checkout signature", () => {
  it("is stable for equivalent drafts (line order / surrounding whitespace)", () => {
    const a = makeDraft({ lines: [{ skuId: "sku-1", qty: 1 }, { skuId: "sku-2", qty: 2 }] });
    const b = makeDraft({
      lines: [{ skuId: "sku-2", qty: 2 }, { skuId: "sku-1", qty: 1 }],
      address: { receiverName: " 张三 ", phone: "13800000000 ", detail: "上海市浦东新区 1 号" },
    });

    expect(computeCheckoutSignature(a)).toBe(computeCheckoutSignature(b));
  });

  it("changes when quantity, address, note, coupon or source changes", () => {
    const base = computeCheckoutSignature(makeDraft());

    expect(computeCheckoutSignature(makeDraft({ lines: [{ skuId: "sku-1", qty: 2 }] }))).not.toBe(base);
    expect(
      computeCheckoutSignature(
        makeDraft({ address: { receiverName: "李四", phone: "13800000000", detail: "上海市浦东新区 1 号" } }),
      ),
    ).not.toBe(base);
    expect(computeCheckoutSignature(makeDraft({ buyerNote: "放门口" }))).not.toBe(base);
    expect(computeCheckoutSignature(makeDraft({ couponCode: "SAVE10" }))).not.toBe(base);
    expect(computeCheckoutSignature(makeDraft({ source: "buyNow" }))).not.toBe(base);
  });
});

describe("checkout idempotency keys", () => {
  it("reuses the same key when the same draft is retried", () => {
    const signature = computeCheckoutSignature(makeDraft());

    const first = acquireCheckoutKey(signature, options());
    const retry = acquireCheckoutKey(signature, options());

    expect(retry).toBe(first);
    // A reload keeps sessionStorage: the key survives, so the retry is still deduped.
    expect(peekCheckoutKey(signature, options())).toBe(first);
  });

  it("mints a new key after a confirmed success", () => {
    const signature = computeCheckoutSignature(makeDraft());

    const first = acquireCheckoutKey(signature, options());
    completeCheckoutAttempt(signature, options());
    const second = acquireCheckoutKey(signature, options());

    expect(peekCheckoutKey(signature, options())).toBe(second);
    expect(second).not.toBe(first);
    expect(storage.getItem(CHECKOUT_IDEMPOTENCY_STORAGE_KEY)).toContain(second);
    expect(storage.getItem(CHECKOUT_IDEMPOTENCY_STORAGE_KEY)).not.toContain(first);
  });

  it("keeps the key after a failed submit so retry is deduped", () => {
    const signature = computeCheckoutSignature(makeDraft());
    const first = acquireCheckoutKey(signature, options());

    // The submit threw (timeout / network): the page only re-renders the error,
    // it never calls complete/abandon.
    expect(acquireCheckoutKey(signature, options())).toBe(first);
  });

  it("rotates the key when the order content changes", () => {
    const firstSignature = computeCheckoutSignature(makeDraft());
    const first = acquireCheckoutKey(firstSignature, options());

    const editedSignature = computeCheckoutSignature(makeDraft({ buyerNote: "改天送" }));
    const edited = acquireCheckoutKey(editedSignature, options());

    expect(edited).not.toBe(first);
    expect(peekCheckoutKey(firstSignature, options())).toBe(first);
  });

  it("rotates on explicit abandon", () => {
    const signature = computeCheckoutSignature(makeDraft());
    const first = acquireCheckoutKey(signature, options());

    abandonCheckoutAttempt(signature, options());

    expect(peekCheckoutKey(signature, options())).toBeNull();
    expect(acquireCheckoutKey(signature, options())).not.toBe(first);
  });

  it("never reuses a key older than the 24h dedupe window", () => {
    const signature = computeCheckoutSignature(makeDraft());
    const start = 1_700_000_000_000;

    const first = acquireCheckoutKey(signature, options({ now: () => start }));
    const later = acquireCheckoutKey(
      signature,
      options({ now: () => start + CHECKOUT_IDEMPOTENCY_TTL_MS + 1 }),
    );

    expect(later).not.toBe(first);
  });

  it("works without storage (private mode) by still returning a key", () => {
    const signature = computeCheckoutSignature(makeDraft());

    const first = acquireCheckoutKey(signature, { storage: null, generateKey: () => "fallback-1" });
    const second = acquireCheckoutKey(signature, { storage: null, generateKey: () => "fallback-2" });

    expect(first).toBe("fallback-1");
    expect(second).toBe("fallback-2");
  });

  it("survives corrupted storage payloads", () => {
    storage.setItem(CHECKOUT_IDEMPOTENCY_STORAGE_KEY, "{not json");
    const signature = computeCheckoutSignature(makeDraft());

    expect(acquireCheckoutKey(signature, options())).toBe("key-1");
  });
});

describe("submission lock", () => {
  it("runs a double tap only once", async () => {
    const lock = createSubmissionLock();
    let resolveTask: (value: string) => void = () => undefined;
    const task = vi.fn(
      () => new Promise<string>((resolve) => {
        resolveTask = resolve;
      }),
    );

    const first = lock.run(task);
    const second = lock.run(task);

    await expect(second).resolves.toEqual({ started: false });
    expect(task).toHaveBeenCalledTimes(1);
    expect(lock.pending).toBe(true);

    resolveTask("order-1");
    await expect(first).resolves.toEqual({ started: true, value: "order-1" });
    expect(lock.pending).toBe(false);
  });

  it("releases the lock after a failure so the user can retry", async () => {
    const lock = createSubmissionLock();

    await expect(lock.run(async () => {
      throw new Error("network");
    })).rejects.toThrow("network");
    expect(lock.pending).toBe(false);

    await expect(lock.run(async () => "retried")).resolves.toEqual({ started: true, value: "retried" });
  });
});

describe("checkout submit loop (as wired in pages/Checkout)", () => {
  it("sends one request per double tap, retries with the same key and rotates after success", async () => {
    const lock = createSubmissionLock();
    const signature = computeCheckoutSignature(makeDraft());
    const sentKeys: string[] = [];
    let failNext = true;

    const pageSubmit = () => lock.run(async () => {
      const key = acquireCheckoutKey(signature, options());
      sentKeys.push(key);
      if (failNext) {
        failNext = false;
        throw new Error("timeout");
      }
      completeCheckoutAttempt(signature, options());
    });

    // Double tap: only the first submission starts.
    const first = pageSubmit();
    first.catch(() => undefined); // keep the intentional rejection handled
    const second = pageSubmit();
    await expect(second).resolves.toEqual({ started: false });
    await expect(first).rejects.toThrow("timeout");
    expect(sentKeys).toHaveLength(1);

    // Retry after failure reuses the very same key (server dedupes the order).
    await expect(pageSubmit()).resolves.toEqual({ started: true, value: undefined });
    expect(sentKeys).toHaveLength(2);
    expect(sentKeys[1]).toBe(sentKeys[0]);

    // Next checkout with identical content is a new order -> new key.
    await expect(pageSubmit()).resolves.toEqual({ started: true, value: undefined });
    expect(sentKeys).toHaveLength(3);
    expect(sentKeys[2]).not.toBe(sentKeys[0]);
  });
});
