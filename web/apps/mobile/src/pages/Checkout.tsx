import { useState } from "react";
import { useLocation, useNavigate } from "react-router-dom";
import { createPointsOrder } from "../lib/orders";
import { usePointsRate } from "../lib/points";

interface CheckoutState {
  skuId: string;
  spuTitle: string;
  skuTitle: string;
  coverUrl: string | null;
  unitPriceMinor: number;
  maxQuantity: number;
}

export default function Checkout() {
  const navigate = useNavigate();
  const location = useLocation();
  const state = location.state as CheckoutState | null;
  const rate = usePointsRate();
  const pointsPerUsdt = rate.data?.pointsPerUsdt ?? 100;
  const [quantity, setQuantity] = useState(1);
  const [receiverName, setReceiverName] = useState("");
  const [phone, setPhone] = useState("");
  const [detail, setDetail] = useState("");
  const [buyerNote, setBuyerNote] = useState("");
  const [paymentPassword, setPaymentPassword] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [pending, setPending] = useState(false);

  if (!state) {
    return (
      <div className="p-6 text-sm text-[var(--text-2)]">
        商品信息已失效，请返回商品详情重新下单。
        <button type="button" onClick={() => navigate(-1)} className="ml-1 text-brand">返回</button>
      </div>
    );
  }

  const points = Math.max(1, Math.ceil((state.unitPriceMinor * quantity * pointsPerUsdt) / 1_000_000));
  const valid = receiverName.trim() && phone.trim() && detail.trim() && /^\d{6}$/.test(paymentPassword);

  async function submit() {
    setError(null);
    if (!valid || pending) return;
    setPending(true);
    try {
      const order = await createPointsOrder({
        skuId: state!.skuId,
        quantity,
        receiverName,
        phone,
        detail,
        buyerNote,
        paymentPassword,
      });
      navigate(`/orders/${encodeURIComponent(order.orderNo)}`, { replace: true });
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "下单失败");
    } finally {
      setPending(false);
    }
  }

  return (
    <div className="pb-28">
      <header className="sticky top-0 z-10 flex h-12 items-center justify-center border-b border-[var(--line)] bg-white/95 text-sm font-semibold backdrop-blur-xl">
        <button type="button" aria-label="返回" onClick={() => navigate(-1)}
          className="absolute left-3 text-lg text-[var(--text-2)]">‹</button>
        确认订单
      </header>
      <section className="mx-3 mt-3 rounded-2xl bg-white p-4 shadow-[var(--shadow-card)]">
        <div className="flex gap-3">
          {state.coverUrl ? <img src={state.coverUrl} alt={state.spuTitle} className="h-16 w-16 rounded-xl object-cover" /> : null}
          <div className="min-w-0 flex-1">
            <p className="truncate text-sm font-semibold">{state.spuTitle}</p>
            <p className="mt-0.5 truncate text-[11px] text-[var(--text-3)]">{state.skuTitle}</p>
            <p className="mt-1 text-sm font-semibold text-price">{points.toLocaleString("zh-CN")} 积分</p>
          </div>
        </div>
        <div className="mt-4 flex items-center justify-between text-sm">
          <span>数量</span>
          <span className="flex items-center gap-3">
            <button type="button" onClick={() => setQuantity(Math.max(1, quantity - 1))}
              className="h-7 w-7 rounded-full border border-black/10">−</button>
            <span className="font-num w-8 text-center font-semibold">{quantity}</span>
            <button type="button" onClick={() => setQuantity(Math.min(Math.max(state.maxQuantity, 1), quantity + 1))}
              className="h-7 w-7 rounded-full border border-black/10">+</button>
          </span>
        </div>
      </section>

      <section className="mx-3 mt-3 space-y-3 rounded-2xl bg-white p-4 shadow-[var(--shadow-card)]">
        <h2 className="text-sm font-semibold">收货信息</h2>
        <input value={receiverName} onChange={(event) => setReceiverName(event.target.value)}
          placeholder="收货人姓名" className="w-full rounded-xl bg-[var(--bg-page)] px-3 py-2.5 text-sm outline-none" />
        <input value={phone} onChange={(event) => setPhone(event.target.value)} inputMode="tel"
          placeholder="手机号" className="w-full rounded-xl bg-[var(--bg-page)] px-3 py-2.5 text-sm outline-none" />
        <textarea value={detail} onChange={(event) => setDetail(event.target.value)} rows={2}
          placeholder="详细地址" className="w-full rounded-xl bg-[var(--bg-page)] px-3 py-2.5 text-sm outline-none" />
        <input value={buyerNote} onChange={(event) => setBuyerNote(event.target.value)}
          placeholder="订单备注（选填）" className="w-full rounded-xl bg-[var(--bg-page)] px-3 py-2.5 text-sm outline-none" />
      </section>

      <section className="mx-3 mt-3 rounded-2xl bg-white p-4 shadow-[var(--shadow-card)]">
        <h2 className="text-sm font-semibold">支付方式</h2>
        <p className="mt-1 text-[11px] text-[var(--text-3)]">积分支付，下单时直接扣除积分</p>
        <input value={paymentPassword} onChange={(event) => setPaymentPassword(event.target.value.replace(/\D/g, "").slice(0, 6))}
          inputMode="numeric" type="password" placeholder="6 位支付密码"
          className="mt-3 w-full rounded-xl bg-[var(--bg-page)] px-3 py-2.5 text-sm outline-none" />
      </section>

      {error ? <p className="mx-3 mt-2 text-center text-[11px] text-red-500">{error}</p> : null}

      <div className="fixed inset-x-0 bottom-0 z-20 flex items-center justify-between gap-3 border-t border-[var(--line)] bg-white/95 px-4 py-3 shadow-[0_-8px_24px_rgba(10,39,64,0.08)] backdrop-blur-xl"
        style={{ paddingBottom: "calc(12px + var(--safe-bottom))" }}>
        <div>
          <p className="text-[11px] text-[var(--text-3)]">合计消耗</p>
          <p className="font-num text-lg font-extrabold text-price">{points.toLocaleString("zh-CN")} 积分</p>
        </div>
        <button type="button" onClick={() => void submit()} disabled={!valid || pending}
          className="rounded-full bg-brand-gradient px-6 py-2.5 text-sm font-semibold text-white disabled:opacity-50">
          {pending ? "提交中…" : "提交订单"}
        </button>
      </div>
    </div>
  );
}
