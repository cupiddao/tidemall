import { useState } from "react";
import { Link } from "react-router-dom";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { assetUrl } from "../lib/assets";
import {
  fetchMyPointsRedemptions,
  fetchPointsAccount,
  fetchPointsProducts,
  redeemPointsProduct,
  type PointsProductView,
} from "../lib/points";
import { useSessionToken } from "../lib/session";
import { APP_ROUTES } from "../components/appRoutes";

function formatPoints(value: number): string {
  return value.toLocaleString("zh-CN");
}

function RedeemSheet({
  product,
  balance,
  pending,
  error,
  onCancel,
  onConfirm,
}: {
  product: PointsProductView;
  balance: number;
  pending: boolean;
  error: string | null;
  onCancel: () => void;
  onConfirm: () => void;
}) {
  const after = balance - product.pointsPrice;
  return (
    <div className="fixed inset-0 z-40 flex items-end bg-black/40" onClick={onCancel}>
      <div
        className="w-full rounded-t-3xl bg-white p-5 pb-8 shadow-[0_-8px_30px_rgba(0,0,0,0.18)]"
        onClick={(event) => event.stopPropagation()}
      >
        <p className="text-base font-semibold">确认兑换</p>
        <div className="mt-4 flex items-center gap-3">
          <img
            src={assetUrl(product.coverUrl)}
            alt={product.title}
            className="h-16 w-16 rounded-xl object-cover"
          />
          <div className="flex-1">
            <p className="text-sm font-medium">{product.title}</p>
            <p className="mt-1 text-[11px] text-[var(--text-3)]">{product.subtitle ?? "积分好物"}</p>
          </div>
          <p className="font-num text-sm font-bold text-price">
            {formatPoints(product.pointsPrice)} 积分
          </p>
        </div>
        <dl className="mt-4 space-y-1 rounded-xl bg-[var(--bg-muted,#f7f7f9)] p-3 text-[11px] text-[var(--text-2)]">
          <div className="flex justify-between">
            <dt>当前积分</dt>
            <dd className="font-num">{formatPoints(balance)}</dd>
          </div>
          <div className="flex justify-between">
            <dt>兑换后剩余</dt>
            <dd className="font-num">{after >= 0 ? formatPoints(after) : "积分不足"}</dd>
          </div>
        </dl>
        {error ? <p className="mt-2 text-center text-[11px] text-red-500">{error}</p> : null}
        <div className="mt-4 flex gap-3">
          <button
            type="button"
            onClick={onCancel}
            className="flex-1 rounded-full border border-black/10 py-2.5 text-sm text-[var(--text-2)]"
          >
            再想想
          </button>
          <button
            type="button"
            disabled={pending || after < 0}
            onClick={onConfirm}
            className="flex-1 rounded-full bg-brand-gradient py-2.5 text-sm font-semibold text-white disabled:opacity-50"
          >
            {pending ? "兑换中…" : "确认兑换"}
          </button>
        </div>
      </div>
    </div>
  );
}

export default function Points() {
  const token = useSessionToken();
  const queryClient = useQueryClient();
  const [confirming, setConfirming] = useState<PointsProductView | null>(null);
  const [feedback, setFeedback] = useState<string | null>(null);

  const accountQuery = useQuery({
    queryKey: ["points", "account"],
    queryFn: fetchPointsAccount,
    enabled: Boolean(token),
  });
  const productsQuery = useQuery({ queryKey: ["points", "products"], queryFn: fetchPointsProducts });
  const redemptionsQuery = useQuery({
    queryKey: ["points", "redemptions"],
    queryFn: fetchMyPointsRedemptions,
    enabled: Boolean(token),
  });
  const redeemMutation = useMutation({
    mutationFn: redeemPointsProduct,
    onSuccess: (redemption) => {
      setConfirming(null);
      setFeedback(`已兑换「${redemption.productTitle}」，扣除 ${formatPoints(redemption.pointsCost)} 积分`);
      void queryClient.invalidateQueries({ queryKey: ["points"] });
    },
    onError: () => {
      // 售罄/限兑/余额不足都可能来自过期数据，失败后刷新列表与余额
      void queryClient.invalidateQueries({ queryKey: ["points"] });
    },
  });

  const balance = accountQuery.data?.balance ?? 0;

  return (
    <div className="px-3 pb-28 pt-4">
      <div className="mb-3 flex items-center justify-between">
        <h1 className="text-base font-semibold">积分兑换</h1>
        <span className="text-[11px] text-[var(--text-3)]">积分好物 · 免费兑</span>
      </div>

      <section
        className="relative overflow-hidden rounded-2xl px-5 py-5 text-white shadow-[var(--shadow-card)]"
        style={{ background: "var(--brand-gradient)" }}
      >
        <p className="text-xs opacity-80">可用积分</p>
        <p className="font-num mt-1 text-3xl font-bold tracking-tight">
          {token ? formatPoints(balance) : "--"}
        </p>
        <p className="mt-2 text-[11px] opacity-80">
          {token
            ? `累计获得 ${formatPoints(accountQuery.data?.earnedTotal ?? 0)} · 已兑换 ${formatPoints(
                accountQuery.data?.spentTotal ?? 0,
              )}`
            : "登录后查看积分余额"}
        </p>
        <span className="pointer-events-none absolute -right-6 -top-6 h-24 w-24 rounded-full bg-white/15" />
        <span className="pointer-events-none absolute -bottom-8 right-10 h-16 w-16 rounded-full bg-white/10" />
      </section>

      {!token ? (
        <div className="mt-3 flex items-center justify-between gap-2 rounded-xl bg-white px-3 py-2.5 shadow-[var(--shadow-card)]">
          <span className="text-[11px] text-[var(--text-2)]">登录后即可兑换积分好物</span>
          <Link
            to={APP_ROUTES.login}
            state={{ from: APP_ROUTES.points }}
            className="shrink-0 rounded-full bg-brand-gradient px-4 py-1.5 text-[11px] font-semibold text-white"
          >
            登录 / 注册
          </Link>
        </div>
      ) : null}

      {token && accountQuery.isError ? (
        <p className="mt-2 text-center text-[11px] text-red-500">
          积分余额加载失败
          <button type="button" className="ml-1 underline" onClick={() => void accountQuery.refetch()}>
            重试
          </button>
        </p>
      ) : null}

      {feedback ? (
        <p className="mt-3 rounded-xl bg-emerald-50 px-3 py-2 text-[11px] text-emerald-600">{feedback}</p>
      ) : null}

      <section className="mt-4">
        <div className="mb-2 flex items-center justify-between">
          <h2 className="text-sm font-semibold">积分好物</h2>
          <span className="text-[11px] text-[var(--text-3)]">
            {productsQuery.data?.length ?? 0} 件
          </span>
        </div>
        {productsQuery.isLoading ? (
          <p className="py-8 text-center text-sm text-[var(--text-3)]">加载中…</p>
        ) : productsQuery.isError ? (
          <p className="py-8 text-center text-sm text-[var(--text-3)]">
            积分商品加载失败
            <button type="button" className="ml-1 underline" onClick={() => void productsQuery.refetch()}>
              重试
            </button>
          </p>
        ) : !productsQuery.data?.length ? (
          <p className="py-8 text-center text-sm text-[var(--text-3)]">暂无积分商品，敬请期待</p>
        ) : (
          <div className="grid grid-cols-2 gap-3">
            {productsQuery.data.map((product) => {
              const soldOut = product.stock - product.exchanged <= 0;
              const progress = product.stock === 0 ? 100 : Math.min(100, Math.round((product.exchanged / product.stock) * 100));
              return (
                <article
                  key={product.id}
                  className="overflow-hidden rounded-2xl bg-white shadow-[var(--shadow-card)]"
                >
                  <div className="relative aspect-[4/3] bg-[var(--bg-muted,#f7f7f9)]">
                    <img
                      src={assetUrl(product.coverUrl)}
                      alt={product.title}
                      loading="lazy"
                      className="h-full w-full object-cover"
                    />
                    {soldOut ? (
                      <span className="absolute inset-x-0 bottom-0 bg-black/50 py-1 text-center text-[10px] text-white">
                        已兑完
                      </span>
                    ) : null}
                  </div>
                  <div className="p-2.5">
                    <p className="line-clamp-2 min-h-[2.4em] text-xs font-medium leading-snug">
                      {product.title}
                    </p>
                    <div className="mt-1 flex items-baseline gap-1">
                      <span className="font-num text-sm font-bold text-price">
                        {formatPoints(product.pointsPrice)}
                      </span>
                      <span className="text-[10px] text-price">积分</span>
                    </div>
                    <div className="mt-1 h-1 overflow-hidden rounded-full bg-black/[0.06]">
                      <span
                        className="block h-full rounded-full bg-brand"
                        style={{ width: `${progress}%` }}
                      />
                    </div>
                    <p className="mt-1 text-[10px] text-[var(--text-3)]">
                      已兑 {product.exchanged}/{product.stock}
                    </p>
                    <button
                      type="button"
                      disabled={!token || soldOut}
                      onClick={() => {
                        setFeedback(null);
                        setConfirming(product);
                      }}
                      className="mt-2 w-full rounded-full bg-brand-gradient py-1.5 text-[11px] font-semibold text-white disabled:opacity-40"
                    >
                      {soldOut ? "已兑完" : token ? "立即兑换" : "登录后兑换"}
                    </button>
                  </div>
                </article>
              );
            })}
          </div>
        )}
      </section>

      <section className="mt-5">
        <h2 className="mb-2 text-sm font-semibold">我的兑换</h2>
        {!token ? (
          <p className="rounded-xl bg-orange-50 p-3 text-[11px] text-[var(--text-2)]">
            登录后可兑换积分好物。
          </p>
        ) : redemptionsQuery.isLoading ? (
          <p className="py-6 text-center text-sm text-[var(--text-3)]">加载中…</p>
        ) : redemptionsQuery.isError ? (
          <p className="py-6 text-center text-sm text-[var(--text-3)]">
            兑换记录加载失败
            <button type="button" className="ml-1 underline" onClick={() => void redemptionsQuery.refetch()}>
              重试
            </button>
          </p>
        ) : !redemptionsQuery.data?.length ? (
          <p className="py-6 text-center text-sm text-[var(--text-3)]">还没有兑换记录</p>
        ) : (
          <div className="space-y-2">
            {redemptionsQuery.data.map((redemption) => (
              <article
                key={redemption.id}
                className="flex items-center justify-between rounded-2xl bg-white p-3 shadow-[var(--shadow-card)]"
              >
                <div>
                  <p className="text-xs font-medium">{redemption.productTitle}</p>
                  <p className="mt-0.5 text-[10px] text-[var(--text-3)]">
                    {new Date(redemption.createdAt).toLocaleString("zh-CN")}
                  </p>
                </div>
                <div className="text-right">
                  <p className="font-num text-xs font-semibold text-price">
                    -{formatPoints(redemption.pointsCost)}
                  </p>
                  <p className="text-[10px] text-[var(--text-3)]">
                    {redemption.status === "COMPLETED" ? "兑换成功" : redemption.status}
                  </p>
                </div>
              </article>
            ))}
          </div>
        )}
      </section>

      {confirming ? (
        <RedeemSheet
          product={confirming}
          balance={balance}
          pending={redeemMutation.isPending}
          error={
            redeemMutation.isError && redeemMutation.error instanceof Error
              ? redeemMutation.error.message
              : null
          }
          onCancel={() => {
            redeemMutation.reset();
            setConfirming(null);
          }}
          onConfirm={() => redeemMutation.mutate(confirming.id)}
        />
      ) : null}
    </div>
  );
}
