import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Link } from "react-router-dom";
import { formatUsdt } from "@tidemall/shared";
import { useSessionToken } from "../lib/session";
import { claimCoupon, fetchCoupons, fetchMyCoupons, type CouponView } from "../lib/catalog";

function label(coupon: Pick<CouponView, "type" | "value">): string {
  return coupon.type === "PERCENT"
    ? `${(coupon.value / 100).toFixed(coupon.value % 100 === 0 ? 0 : 1)}% 折扣`
    : `${formatUsdt(coupon.value)} 立减`;
}

export default function Coupons() {
  const token = useSessionToken();
  const queryClient = useQueryClient();
  const couponsQuery = useQuery({ queryKey: ["coupons", "available"], queryFn: fetchCoupons });
  const mineQuery = useQuery({
    queryKey: ["coupons", "mine"],
    queryFn: () => fetchMyCoupons("UNUSED"),
    enabled: Boolean(token),
  });
  const claimMutation = useMutation({
    mutationFn: claimCoupon,
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ["coupons"] });
      void queryClient.invalidateQueries({ queryKey: ["marketing", "home"] });
    },
  });

  return (
    <div className="px-3 pb-28 pt-4">
      <div className="mb-3 flex items-center justify-between">
        <Link to="/" className="text-sm text-[var(--text-2)]">
          ‹ 返回
        </Link>
        <h1 className="text-base font-semibold">领券中心</h1>
        <span className="w-10" />
      </div>

      {!token ? (
        <p className="mb-3 rounded-xl bg-orange-50 p-3 text-xs text-[var(--text-2)]">
          连接钱包后可领取优惠券，结算时自动校验使用条件。
        </p>
      ) : null}

      {mineQuery.data?.length ? (
        <section className="mb-3">
          <h2 className="mb-2 text-sm font-semibold">我的优惠券</h2>
          <div className="space-y-2">
            {mineQuery.data.map((coupon) => (
              <article key={coupon.id} className="flex items-center justify-between rounded-2xl bg-white p-3 shadow-[var(--shadow-card)]">
                <div>
                  <p className="text-sm font-bold text-price">{label(coupon)}</p>
                  <p className="mt-0.5 text-[11px] text-[var(--text-2)]">{coupon.name}</p>
                  <p className="mt-0.5 text-[10px] text-[var(--text-3)]">
                    满 {formatUsdt(coupon.minSpendMinor)} 可用
                  </p>
                </div>
                <span className="rounded-full bg-brand/10 px-2 py-1 text-[10px] text-brand">待使用</span>
              </article>
            ))}
          </div>
        </section>
      ) : null}

      <section>
        <h2 className="mb-2 text-sm font-semibold">可领取</h2>
        {couponsQuery.isLoading ? (
          <p className="py-8 text-center text-sm text-[var(--text-3)]">加载中…</p>
        ) : !couponsQuery.data?.length ? (
          <p className="py-8 text-center text-sm text-[var(--text-3)]">暂无可领取优惠券</p>
        ) : (
          <div className="space-y-2">
            {couponsQuery.data.map((coupon) => (
              <article key={coupon.id} className="flex items-center justify-between rounded-2xl bg-white p-3 shadow-[var(--shadow-card)]">
                <div className="flex-1">
                  <p className="text-sm font-bold text-price">{label(coupon)}</p>
                  <p className="mt-0.5 text-[11px] text-[var(--text-2)]">{coupon.name}</p>
                  <p className="mt-0.5 text-[10px] text-[var(--text-3)]">
                    满 {formatUsdt(coupon.minSpendMinor)} 可用 · 剩 {coupon.remaining} 张
                  </p>
                </div>
                <button
                  type="button"
                  disabled={!token || coupon.claimedByMe || claimMutation.isPending}
                  onClick={() => claimMutation.mutate(coupon.id)}
                  className="rounded-full bg-brand px-3 py-1.5 text-xs text-white disabled:opacity-50"
                >
                  {coupon.claimedByMe ? "已领取" : "领取"}
                </button>
              </article>
            ))}
          </div>
        )}
        {claimMutation.isError ? (
          <p className="mt-2 text-center text-[11px] text-red-500">
            {claimMutation.error instanceof Error ? claimMutation.error.message : "领取失败"}
          </p>
        ) : null}
      </section>
    </div>
  );
}
