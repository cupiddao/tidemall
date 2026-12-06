import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useMemo, useRef, useState } from "react";
import { Link, useLocation } from "react-router-dom";
import { formatUsdt } from "@tidemall/shared";
import { useSessionToken } from "../lib/session";
import {
  applyCartCleanup,
  cartCleanupFor,
  createOrder,
  getCart,
  quoteOrder,
  type Address,
  type CartView,
  type CheckoutSource,
  type OrderLine,
} from "../lib/shop";
import {
  abandonCheckoutAttempt,
  acquireCheckoutKey,
  completeCheckoutAttempt,
  computeCheckoutSignature,
  createSubmissionLock,
  type CheckoutDraft,
} from "../lib/checkout";
import { applyCoupon, fetchMyCoupons } from "../lib/catalog";
import { assetUrl } from "../lib/assets";

interface CheckoutState {
  lines?: OrderLine[];
  /**
   * `cart` = the user checked out from the cart (deduct the ordered quantity).
   * `buyNow` = the user bought a single SKU from the product page and the cart
   * must stay untouched. State without an explicit source is treated as
   * `buyNow` so the cart is never wiped by an unknown entry point.
   */
  source?: CheckoutSource;
}

interface SubmitPayload extends CheckoutDraft {
  signature: string;
  idempotencyKey: string;
}

export default function Checkout() {
  const token = useSessionToken();
  const location = useLocation();
  const queryClient = useQueryClient();
  const state = (location.state ?? {}) as CheckoutState;
  const source: CheckoutSource = state.source ?? (state.lines?.length ? "buyNow" : "cart");
  const [address, setAddress] = useState<Address>({ receiverName: "", phone: "", detail: "" });
  const [note, setNote] = useState("");
  const [couponCode, setCouponCode] = useState("");
  // Guards against a double tap / two clicks in the same tick before React
  // re-renders with `isPending`.
  const lockRef = useRef<ReturnType<typeof createSubmissionLock> | null>(null);
  if (!lockRef.current) lockRef.current = createSubmissionLock();
  const submitLock = lockRef.current;

  const cartQuery = useQuery({
    queryKey: ["cart"],
    queryFn: getCart,
    enabled: Boolean(token) && !state.lines?.length,
  });
  const lines = useMemo<OrderLine[]>(
    () =>
      state.lines?.length
        ? state.lines
        : (cartQuery.data?.items ?? [])
            .filter((item) => item.selected && item.available)
            .map((item) => ({ skuId: item.skuId, qty: item.qty })),
    [state.lines, cartQuery.data],
  );
  const quoteQuery = useQuery({
    queryKey: ["quote", lines],
    queryFn: () => quoteOrder(lines),
    enabled: token !== null && lines.length > 0,
  });
  const myCouponsQuery = useQuery({
    queryKey: ["coupons", "mine", "UNUSED"],
    queryFn: () => fetchMyCoupons("UNUSED"),
    enabled: Boolean(token),
  });
  const couponQuery = useQuery({
    queryKey: ["coupon", "apply", couponCode, quoteQuery.data?.subtotalMinor, quoteQuery.data?.merchantId],
    queryFn: () => applyCoupon(couponCode, quoteQuery.data!.subtotalMinor, quoteQuery.data!.merchantId),
    enabled: Boolean(couponCode && quoteQuery.data),
    retry: false,
  });
  const createMutation = useMutation({
    mutationFn: (payload: SubmitPayload) =>
      createOrder(
        payload.lines,
        payload.address,
        payload.buyerNote,
        payload.couponCode,
        payload.idempotencyKey,
      ),
    onSuccess: (_order, payload) => {
      // The order exists: rotate the key so a later identical checkout is a
      // brand-new order instead of being deduplicated to this one.
      completeCheckoutAttempt(payload.signature);
      void (async () => {
        await syncCartAfterOrder(payload);
        await queryClient.invalidateQueries({ queryKey: ["cart"] });
        await queryClient.invalidateQueries({ queryKey: ["orders"] });
      })();
    },
    // No onError side effect on purpose: the stored idempotency key is kept so
    // that "retry" is a server-side dedupe of the same order rather than a
    // second order.
  });

  /**
   * Reconciles the cart with a placed order. Only a cart checkout touches the
   * cart and only by the ordered quantity; "buy now" leaves it untouched.
   */
  async function syncCartAfterOrder(payload: SubmitPayload) {
    if (payload.source !== "cart") return;
    let cart = queryClient.getQueryData<CartView>(["cart"]) ?? null;
    if (!cart) {
      cart = await getCart().catch(() => null);
    }
    const steps = cartCleanupFor(payload.source, cart, payload.lines);
    if (!steps.length) return;
    const nextCart = await applyCartCleanup(steps);
    if (nextCart) queryClient.setQueryData(["cart"], nextCart);
  }

  const currentDraft = (): CheckoutDraft => ({
    lines,
    address,
    buyerNote: note.trim() || undefined,
    couponCode: couponCode || undefined,
    source,
  });

  function handleSubmit() {
    if (!canSubmit) return;
    const draft = currentDraft();
    const signature = computeCheckoutSignature(draft);
    void submitLock.run(async () => {
      // Reused for every retry of this exact draft (sessionStorage persists a
      // reload); a new key is only minted when the content changed or after a
      // confirmed success.
      const idempotencyKey = acquireCheckoutKey(signature);
      try {
        await createMutation.mutateAsync({ ...draft, signature, idempotencyKey });
      } catch {
        // Error is rendered from mutation state; keep the key for the retry.
      }
    });
  }

  function handleAbandon() {
    abandonCheckoutAttempt(computeCheckoutSignature(currentDraft()));
    createMutation.reset();
  }

  const addressReady =
    address.receiverName.trim().length > 0 && address.phone.trim().length > 0 && address.detail.trim().length > 0;
  const quote = quoteQuery.data;
  const discount = couponQuery.data?.discountMinor ?? 0;
  const payable = Math.max(0, (quote?.totalMinor ?? 0) - discount);
  const canSubmit = Boolean(token) && addressReady && Boolean(quote) && !createMutation.isPending
    && (!couponCode || (couponQuery.isSuccess && !couponQuery.isFetching));

  if (!token) {
    return (
      <div className="px-4 pt-10 text-center">
        <p className="text-sm text-[var(--text-2)]">连接钱包登录后继续结算</p>
        <div className="mt-4 flex justify-center">
          <Link
            to="/login"
            state={{ from: window.location.pathname }}
            className="rounded-full bg-brand-gradient px-5 py-2 text-sm font-semibold text-white"
          >
            去登录
          </Link>
        </div>
      </div>
    );
  }

  if (createMutation.data) {
    const order = createMutation.data;
    return (
      <div className="px-4 pt-10">
        <div className="rounded-2xl bg-white p-5 text-center shadow-[var(--shadow-card)]">
          <p className="text-3xl">✅</p>
          <h1 className="mt-3 text-lg font-semibold">订单已创建</h1>
          <p className="mt-1 text-xs text-[var(--text-3)]">{order.orderNo}</p>
          <p className="mt-3 text-2xl font-bold text-price">{formatUsdt(order.totalMinor)}</p>
          <p className="mt-2 text-[11px] text-[var(--text-3)]">
            请在 15 分钟内完成 USDT 支付，超时订单将自动关闭。
          </p>
          <div className="mt-5 flex gap-3">
            <Link
              to={`/pay/${order.orderNo}`}
              className="flex-1 rounded-full bg-brand py-2.5 text-center text-sm font-medium text-white"
            >
              去支付
            </Link>
            <Link
              to="/orders"
              className="flex-1 rounded-full border border-brand py-2.5 text-center text-sm text-brand"
            >
              查看订单
            </Link>
          </div>
        </div>
      </div>
    );
  }

  return (
    <div className="px-3 pb-28 pt-4">
      <div className="mb-3 flex items-center justify-between">
        <Link to="/cart" className="text-sm text-[var(--text-2)]">
          ‹ 返回
        </Link>
        <h1 className="text-base font-semibold">确认订单</h1>
        <span className="w-10" />
      </div>

      <section className="rounded-2xl bg-white p-4 shadow-[var(--shadow-card)]">
        <p className="text-xs text-[var(--text-3)]">收货地址</p>
        <div className="mt-2 space-y-2">
          <input
            value={address.receiverName}
            onChange={(event) => setAddress({ ...address, receiverName: event.target.value })}
            placeholder="收货人"
            className="w-full rounded-xl bg-[var(--bg-page)] px-3 py-2 text-sm outline-none"
          />
          <input
            value={address.phone}
            onChange={(event) => setAddress({ ...address, phone: event.target.value })}
            placeholder="手机号"
            className="w-full rounded-xl bg-[var(--bg-page)] px-3 py-2 text-sm outline-none"
          />
          <input
            value={address.detail}
            onChange={(event) => setAddress({ ...address, detail: event.target.value })}
            placeholder="详细地址"
            className="w-full rounded-xl bg-[var(--bg-page)] px-3 py-2 text-sm outline-none"
          />
          <input
            value={note}
            onChange={(event) => setNote(event.target.value)}
            placeholder="买家留言（可选）"
            className="w-full rounded-xl bg-[var(--bg-page)] px-3 py-2 text-sm outline-none"
          />
        </div>
      </section>

      <section className="mt-3 rounded-2xl bg-white p-4">
        <h2 className="text-xs text-[var(--text-3)]">商品清单</h2>
        {!lines.length ? (
          <p className="py-6 text-center text-sm text-[var(--text-3)]">请先在购物车选择商品</p>
        ) : quoteQuery.isLoading ? (
          <p className="py-6 text-center text-sm text-[var(--text-3)]">试算中…</p>
        ) : quoteQuery.isError ? (
          <p className="py-6 text-center text-sm text-red-500">试算失败，请检查商品是否可售</p>
        ) : (
          <>
            <div className="mt-2 space-y-3">
              {(quote?.items ?? []).map((item) => (
                <div key={item.skuId} className="flex items-center gap-3">
                  <div className="flex h-14 w-14 shrink-0 items-center justify-center overflow-hidden rounded-lg bg-orange-50 text-2xl">
                    {item.imageUrl ? (
                      <img src={assetUrl(item.imageUrl)} alt={item.spuTitle} className="h-full w-full object-cover" />
                    ) : (
                      "🛍️"
                    )}
                  </div>
                  <div className="min-w-0 flex-1">
                    <p className="line-clamp-1 text-sm">{item.spuTitle}</p>
                    <p className="mt-0.5 text-[11px] text-[var(--text-3)]">
                      {item.skuTitle} · x{item.qty}
                    </p>
                  </div>
                  <span className="text-sm font-semibold text-price">{formatUsdt(item.amountMinor)}</span>
                </div>
              ))}
            </div>
            <dl className="mt-4 space-y-2 border-t border-dashed border-black/10 pt-3 text-sm">
              <div className="flex justify-between">
                <dt className="text-[var(--text-2)]">商品金额</dt>
                <dd>{formatUsdt(quote?.subtotalMinor ?? 0)}</dd>
              </div>
              <div className="flex justify-between">
                <dt className="text-[var(--text-2)]">运费</dt>
                <dd>{formatUsdt(quote?.shippingMinor ?? 0)}</dd>
              </div>
              {discount > 0 ? (
                <div className="flex justify-between text-brand">
                  <dt>优惠券</dt>
                  <dd>-{formatUsdt(discount)}</dd>
                </div>
              ) : null}
              <div className="flex justify-between">
                <dt className="text-[var(--text-2)]">合计</dt>
                <dd className="text-lg font-bold text-price">{formatUsdt(payable)}</dd>
              </div>
            </dl>
          </>
        )}
      </section>

      <section className="mt-3 rounded-2xl bg-white p-4">
        <div className="flex items-center justify-between">
          <h2 className="text-xs text-[var(--text-3)]">优惠券</h2>
          <Link to="/coupons" className="text-[11px] text-brand">
            领券中心
          </Link>
        </div>
        <select
          value={couponCode}
          onChange={(event) => setCouponCode(event.target.value)}
          className="mt-2 w-full rounded-xl bg-[var(--bg-page)] px-3 py-2 text-sm outline-none"
        >
          <option value="">不使用优惠券</option>
          {(myCouponsQuery.data ?? []).map((coupon) => (
            <option key={coupon.id} value={coupon.code}>
              {coupon.name}（满 {formatUsdt(coupon.minSpendMinor)}）
            </option>
          ))}
        </select>
        {couponQuery.isError ? (
          <p className="mt-1 text-[11px] text-red-500">
            {couponQuery.error instanceof Error ? couponQuery.error.message : "优惠券不可用"}
          </p>
        ) : null}
      </section>

      {createMutation.isError ? (
        <div className="mt-3 text-center">
          <p className="text-xs text-red-500">
            {createMutation.error instanceof Error ? createMutation.error.message : "下单失败，请稍后重试"}
          </p>
          <p className="mt-1 text-[11px] text-[var(--text-3)]">
            可直接点击「重试提交」，同一份订单内容不会重复下单。
          </p>
          <button type="button" onClick={handleAbandon} className="mt-1 text-[11px] text-brand underline">
            放弃本次提交，重新生成订单号
          </button>
        </div>
      ) : null}

      <div className="fixed inset-x-0 bottom-0 flex items-center justify-between border-t border-black/5 bg-white px-4 py-3">
        <div>
          <span className="text-xs text-[var(--text-3)]">应付</span>
          <span className="ml-2 text-lg font-bold text-price">{formatUsdt(payable)}</span>
        </div>
        <button
          type="button"
          disabled={!canSubmit}
          onClick={handleSubmit}
          className="rounded-full bg-brand px-6 py-2 text-sm font-medium text-white disabled:opacity-50"
        >
          {createMutation.isPending ? "提交中…" : createMutation.isError ? "重试提交" : "提交订单"}
        </button>
      </div>
    </div>
  );
}
