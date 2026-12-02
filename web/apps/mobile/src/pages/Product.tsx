import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import { formatUsdt } from "@tidemall/shared";
import { WalletButton } from "../components/WalletButton";
import { fetchProduct } from "../lib/catalog";
import { useSessionToken } from "../lib/session";
import { addToCart } from "../lib/shop";
import { findProduct } from "../mock";

export default function Product() {
  const { spuId } = useParams();
  const navigate = useNavigate();
  const token = useSessionToken();
  const queryClient = useQueryClient();
  const [hint, setHint] = useState<string | null>(null);
  const query = useQuery({
    queryKey: ["catalog", "product", spuId],
    queryFn: () => fetchProduct(spuId!),
    enabled: Boolean(spuId),
  });

  const detail = query.data;
  const fallback = spuId ? findProduct(spuId) : undefined;
  const sku = detail?.skus.find((item) => item.status === "ACTIVE" && item.available > 0)
    ?? detail?.skus.find((item) => item.status === "ACTIVE");
  const title = detail?.title ?? fallback?.title;
  const coverUrl = detail?.coverUrl ?? null;
  const coverEmoji = fallback?.cover ?? "🛍️";
  const priceMinor = sku?.priceMinor ?? fallback?.priceMinor ?? 0;
  const originalPriceMinor = sku?.originalPriceMinor ?? fallback?.originalPriceMinor ?? null;
  const merchant = detail?.merchantName ?? fallback?.merchant ?? "平台认证商户";
  const description = detail?.description
    ?? "支持 USDT（BEP-20）支付，付款进入智能合约托管，确认收货 7 天后自动结算给商户。如遇未发货或质量问题，可在订单页发起售后，由平台仲裁后原路退款。";

  const cartMutation = useMutation({
    mutationFn: () => addToCart(sku!.id, 1),
    onSuccess: () => {
      setHint("已加入购物车");
      void queryClient.invalidateQueries({ queryKey: ["cart"] });
    },
    onError: (error) => setHint(error instanceof Error ? error.message : "加入购物车失败"),
  });

  if (query.isLoading) {
    return <div className="p-6 text-sm text-[var(--text-2)]">加载中…</div>;
  }

  if (!title) {
    return (
      <div className="p-6 text-sm text-[var(--text-2)]">
        商品不存在，
        <Link to="/" className="text-brand">
          返回首页
        </Link>
      </div>
    );
  }

  function buyNow() {
    if (!sku) {
      return;
    }
    // `buyNow` tells checkout to leave the cart untouched after the order is
    // created (the user may already own other quantities of this SKU).
    navigate("/checkout", { state: { lines: [{ skuId: sku.id, qty: 1 }], source: "buyNow" } });
  }

  return (
    <div className="pb-28">
      <div className="relative mx-3 mt-3 h-[340px] overflow-hidden rounded-[24px] bg-gradient-to-br from-[#fff1ea] via-[#fff8f2] to-[#ffe4eb] text-8xl shadow-[var(--shadow-card)]">
        {coverUrl ? (
          <img src={coverUrl} alt={title} className="h-full w-full object-cover" />
        ) : (
          <span className="flex h-full items-center justify-center">{coverEmoji}</span>
        )}
        <button
          type="button"
          onClick={() => navigate(-1)}
          aria-label="返回"
          className="absolute left-3 top-3 flex h-9 w-9 items-center justify-center rounded-full bg-white/85 text-lg text-[var(--text-1)] shadow-sm backdrop-blur"
        >
          ‹
        </button>
        <span className="absolute right-3 top-3 rounded-full bg-black/20 px-2.5 py-1 text-[10px] text-white backdrop-blur">
          1 / 1
        </span>
      </div>

      <section className="relative z-10 mx-3 -mt-5 rounded-[18px] bg-white p-4 shadow-[var(--shadow-soft)]">
        <div className="flex items-baseline gap-2">
          <span className="font-num text-[28px] font-extrabold leading-none text-price">{formatUsdt(priceMinor)}</span>
          {originalPriceMinor && originalPriceMinor > priceMinor ? (
            <span className="font-num text-xs text-[var(--text-4)] line-through">{formatUsdt(originalPriceMinor)}</span>
          ) : null}
          <span className="rounded-full bg-[var(--brand-soft)] px-2 py-0.5 text-[10px] font-medium text-brand">USDT</span>
        </div>
        <h1 className="mt-2.5 text-[17px] font-semibold leading-snug">{title}</h1>
        <p className="mt-2 text-[11px] text-[var(--text-3)]">
          {sku ? `库存 ${sku.available} · ` : "暂时缺货 · "}48h 内发货 · 支持 7 天无理由
        </p>
        <div className="mt-3 flex gap-2">
          <span className="rounded-full bg-[var(--bg-page)] px-2.5 py-1 text-[10px] text-[var(--text-2)]">USDT 托管</span>
          <span className="rounded-full bg-[var(--bg-page)] px-2.5 py-1 text-[10px] text-[var(--text-2)]">平台认证</span>
          <span className="rounded-full bg-[var(--bg-page)] px-2.5 py-1 text-[10px] text-[var(--text-2)]">7 天无理由</span>
        </div>
      </section>

      <section className="mx-3 mt-3 flex items-center justify-between rounded-[16px] bg-white p-4 shadow-[var(--shadow-card)]">
        <div>
          <p className="text-sm font-medium">{merchant}</p>
          <p className="mt-0.5 text-[11px] text-[var(--text-3)]">已通过平台认证 · 托管交易</p>
        </div>
        <button type="button" className="rounded-full border border-brand/60 px-3 py-1 text-xs text-brand">
          进店
        </button>
      </section>

      <section className="mx-3 mt-3 rounded-[16px] bg-white p-4 text-sm leading-7 text-[var(--text-2)] shadow-[var(--shadow-card)]">
        <h2 className="mb-2 text-sm font-semibold text-[var(--text-1)]">商品详情</h2>
        {description}
      </section>

      {!token ? (
        <section className="mx-3 mt-3 flex items-center justify-between rounded-[16px] bg-white p-4 shadow-[var(--shadow-card)]">
          <span className="text-xs text-[var(--text-2)]">登录后可加入购物车与下单</span>
          <WalletButton />
        </section>
      ) : null}

      {hint ? <p className="mx-3 mt-2 text-center text-xs text-brand">{hint}</p> : null}

      <div
        className="fixed inset-x-0 bottom-0 z-20 flex gap-3 border-t border-black/[0.04] bg-white/95 px-3 py-3 shadow-[0_-6px_20px_rgba(20,20,40,0.06)] backdrop-blur-xl"
        style={{ paddingBottom: "calc(12px + var(--safe-bottom))" }}
      >
        <button
          type="button"
          disabled={!sku || !token || cartMutation.isPending}
          onClick={() => cartMutation.mutate()}
          className="flex-1 rounded-full border border-brand py-2.5 text-sm text-brand disabled:opacity-50"
        >
          {cartMutation.isPending ? "加入中…" : "加入购物车"}
        </button>
        <button
          type="button"
          onClick={buyNow}
          disabled={!sku || !token || priceMinor <= 0}
          className="flex-1 rounded-full bg-brand py-2.5 text-sm font-medium text-white disabled:opacity-50"
        >
          立即购买
        </button>
      </div>
    </div>
  );
}
