import { useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import { APP_ROUTES } from "../components/appRoutes";
import { CatalogRedeemDialog } from "../components/CatalogRedeemDialog";
import { fetchProduct } from "../lib/catalog";
import { catalogPointsPrice, usePointsRate } from "../lib/points";
import { useSessionToken } from "../lib/session";
import { findProduct } from "../mock";

export default function Product() {
  const { spuId } = useParams();
  const navigate = useNavigate();
  const token = useSessionToken();
  const [redeemOpen, setRedeemOpen] = useState(false);
  const [feedback, setFeedback] = useState<string | null>(null);
  const query = useQuery({
    queryKey: ["catalog", "product", spuId],
    queryFn: () => fetchProduct(spuId!),
    enabled: Boolean(spuId),
  });
  const rateQuery = usePointsRate();

  const detail = query.data;
  const fallback = spuId ? findProduct(spuId) : undefined;
  const sku = detail?.skus.find((item) => item.status === "ACTIVE" && item.available > 0)
    ?? detail?.skus.find((item) => item.status === "ACTIVE");
  const title = detail?.title ?? fallback?.title;
  const coverUrl = detail?.coverUrl ?? null;
  const coverEmoji = fallback?.cover ?? "🛍️";
  const priceMinor = sku?.priceMinor ?? fallback?.priceMinor ?? 0;
  const points = catalogPointsPrice(priceMinor, rateQuery.data?.pointsPerUsdt ?? 100);
  const description = detail?.description
    ?? "本商品支持积分兑换，兑换后将从积分账户扣除对应积分，并生成积分兑换记录。";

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

  function openRedeem() {
    if (!sku) return;
    if (!token) {
      navigate(APP_ROUTES.login, { state: { from: `/product/${spuId}` } });
      return;
    }
    setFeedback(null);
    setRedeemOpen(true);
  }

  function openCheckout() {
    if (!sku) return;
    if (!token) {
      navigate(APP_ROUTES.login, { state: { from: `/product/${spuId}` } });
      return;
    }
    navigate(APP_ROUTES.checkout, {
      state: {
        skuId: sku.id,
        spuTitle: title,
        skuTitle: sku.title,
        coverUrl,
        unitPriceMinor: sku.priceMinor,
        maxQuantity: Math.min(sku.available, 99),
      },
    });
  }

  return (
    <div className="pb-28">
      <div className="relative mx-3 mt-3 h-[340px] overflow-hidden rounded-[24px] bg-gradient-to-br from-[#eef4fa] via-[#f7fafd] to-[#e6eef7] text-8xl shadow-[var(--shadow-card)]">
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
      </div>

      <section className="relative z-10 mx-3 -mt-5 rounded-[18px] bg-white p-4 shadow-[var(--shadow-soft)]">
        <div className="flex items-baseline gap-2">
          <span className="font-num text-[28px] font-extrabold leading-none text-price">
            {points.toLocaleString("zh-CN")}
          </span>
          <span className="text-xs font-medium text-[var(--text-3)]">积分兑换</span>
        </div>
        <h1 className="mt-2.5 text-[17px] font-semibold leading-snug">{title}</h1>
        <p className="mt-2 text-[11px] text-[var(--text-3)]">
          {sku ? `库存 ${sku.available} · ` : "暂时缺货 · "}积分下单后进入订单流程，平台发货
        </p>
        <div className="mt-3 flex gap-2">
          <span className="rounded-full bg-[var(--gold-soft)] px-2.5 py-1 text-[10px] text-[#8a6410]">
            积分兑换
          </span>
          <span className="rounded-full bg-[var(--bg-page)] px-2.5 py-1 text-[10px] text-[var(--text-2)]">
            平台认证
          </span>
        </div>
      </section>

      <section className="mx-3 mt-3 rounded-[16px] bg-white p-4 text-sm leading-7 text-[var(--text-2)] shadow-[var(--shadow-card)]">
        <h2 className="mb-2 text-sm font-semibold text-[var(--text-1)]">商品详情</h2>
        {description}
      </section>

      {!token ? (
        <section className="mx-3 mt-3 flex items-center justify-between rounded-[16px] bg-white p-4 shadow-[var(--shadow-card)]">
          <span className="text-xs text-[var(--text-2)]">登录后可使用积分兑换</span>
          <Link
            to={APP_ROUTES.login}
            state={{ from: `/product/${spuId}` }}
            className="rounded-full bg-brand-gradient px-4 py-1.5 text-[11px] font-semibold text-white"
          >
            去登录
          </Link>
        </section>
      ) : null}

      {feedback ? (
        <p className="mx-3 mt-2 rounded-xl bg-emerald-50 px-3 py-2 text-center text-[11px] text-emerald-600">
          {feedback}
        </p>
      ) : null}

      <div
        className="fixed inset-x-0 bottom-0 z-20 flex gap-3 border-t border-[var(--line)] bg-white/95 px-3 py-3 shadow-[0_-8px_24px_rgba(10,39,64,0.08)] backdrop-blur-xl"
        style={{ paddingBottom: "calc(12px + var(--safe-bottom))" }}
      >
        <button
          type="button"
          onClick={openCheckout}
          disabled={!sku || (sku.available ?? 0) <= 0}
          className="flex-[2] rounded-full bg-brand-gradient py-2.5 text-sm font-semibold text-white disabled:opacity-50"
        >
          {sku && (sku.available ?? 0) > 0 ? `积分下单（${points.toLocaleString("zh-CN")} 积分）` : "暂时缺货"}
        </button>
        <button
          type="button"
          onClick={openRedeem}
          disabled={!sku || (sku.available ?? 0) <= 0}
          className="flex-1 rounded-full border border-brand/30 py-2.5 text-sm font-semibold text-brand disabled:opacity-50"
        >
          仅兑换
        </button>
      </div>

      {redeemOpen && sku ? (
        <CatalogRedeemDialog
          spuId={spuId!}
          skuId={sku.id}
          title={title}
          skuTitle={sku.title}
          coverUrl={coverUrl}
          unitPriceMinor={sku.priceMinor}
          maxQuantity={Math.min(sku.available, 1_000_000)}
          onClose={() => setRedeemOpen(false)}
          onSuccess={(redemption) => {
            setFeedback(
              `已兑换「${redemption.spuTitle}」×${redemption.quantity}，扣除 ${redemption.pointsCost.toLocaleString(
                "zh-CN",
              )} 积分`,
            );
          }}
        />
      ) : null}
    </div>
  );
}
