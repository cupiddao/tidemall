import { useState } from "react";
import { Link } from "react-router-dom";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ApiError } from "@tidemall/shared";
import { assetUrl } from "../lib/assets";
import {
  fetchPaymentPasswordStatus,
  isValidPaymentPassword,
  type PaymentPasswordStatus,
} from "../lib/payment-password";
import {
  fetchMyPointsRedemptions,
  fetchPointsAccount,
  fetchPointsProducts,
  redeemPointsProduct,
  type PointsProductView,
} from "../lib/points";
import { useSessionToken } from "../lib/session";
import { APP_ROUTES } from "../components/appRoutes";

const PAYMENT_PASSWORD_ERROR_CODES = new Set([
  "PAYMENT_PASSWORD_NOT_SET",
  "INVALID_PAYMENT_PASSWORD",
  "PAYMENT_PASSWORD_LOCKED",
]);

function isPaymentPasswordError(error: unknown): boolean {
  return error instanceof ApiError && PAYMENT_PASSWORD_ERROR_CODES.has(error.code);
}

function formatPoints(value: number): string {
  return value.toLocaleString("zh-CN");
}

function RedeemSheet({
  product,
  balance,
  pending,
  error,
  pin,
  onPinChange,
  quantity,
  maxQuantity,
  onQuantityChange,
  paymentStatus,
  paymentStatusLoading,
  paymentStatusError,
  onRetryPaymentStatus,
  onCancel,
  onConfirm,
}: {
  product: PointsProductView;
  balance: number;
  pending: boolean;
  error: string | null;
  pin: string;
  onPinChange: (next: string) => void;
  quantity: number;
  maxQuantity: number;
  onQuantityChange: (next: number) => void;
  paymentStatus: PaymentPasswordStatus | undefined;
  paymentStatusLoading: boolean;
  paymentStatusError: boolean;
  onRetryPaymentStatus: () => void;
  onCancel: () => void;
  onConfirm: () => void;
}) {
  const totalPoints = product.pointsPrice * quantity;
  const after = balance - totalPoints;
  const passwordSet = paymentStatus?.set === true;
  const passwordMissing = paymentStatus?.set === false;
  const pinReady = isValidPaymentPassword(pin);
  const canConfirm = passwordSet && pinReady && !pending && maxQuantity > 0;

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
          <div className="text-right">
            <p className="font-num text-sm font-bold text-price">{formatPoints(product.pointsPrice)} 积分/份</p>
            <p className="mt-0.5 text-[10px] text-[var(--text-3)]">每人限兑 {product.perUserLimit} 份</p>
          </div>
        </div>
        <div className="mt-4 flex items-center justify-between rounded-xl bg-[var(--bg-muted,#f7f7f9)] px-3 py-2">
          <span className="text-[11px] text-[var(--text-2)]">
            兑换数量（剩余可兑 {Math.max(maxQuantity, 0)} 份）
          </span>
          <div className="flex items-center gap-3">
            <button
              type="button"
              aria-label="减少数量"
              disabled={quantity <= 1}
              onClick={() => onQuantityChange(quantity - 1)}
              className="flex h-7 w-7 items-center justify-center rounded-full border border-black/10 bg-white text-base leading-none text-[var(--text-2)] disabled:opacity-40"
            >
              −
            </button>
            <span className="font-num w-6 text-center text-sm font-semibold">{quantity}</span>
            <button
              type="button"
              aria-label="增加数量"
              disabled={quantity >= maxQuantity}
              onClick={() => onQuantityChange(quantity + 1)}
              className="flex h-7 w-7 items-center justify-center rounded-full border border-black/10 bg-white text-base leading-none text-[var(--text-2)] disabled:opacity-40"
            >
              +
            </button>
          </div>
        </div>
        <dl className="mt-3 space-y-1 rounded-xl bg-[var(--bg-muted,#f7f7f9)] p-3 text-[11px] text-[var(--text-2)]">
          <div className="flex justify-between">
            <dt>当前积分</dt>
            <dd className="font-num">{formatPoints(balance)}</dd>
          </div>
          <div className="flex justify-between">
            <dt>合计消耗</dt>
            <dd className="font-num text-price">
              {formatPoints(totalPoints)}（{quantity} 份）
            </dd>
          </div>
          <div className="flex justify-between">
            <dt>兑换后剩余</dt>
            <dd className="font-num">{after >= 0 ? formatPoints(after) : "积分不足"}</dd>
          </div>
        </dl>
        {paymentStatusLoading ? (
          <p className="mt-3 text-center text-[11px] text-[var(--text-3)]">支付密码状态加载中…</p>
        ) : paymentStatusError ? (
          <p className="mt-3 text-center text-[11px] text-red-500">
            支付密码状态加载失败
            <button type="button" className="ml-1 underline" onClick={onRetryPaymentStatus}>
              重试
            </button>
          </p>
        ) : passwordMissing ? (
          <div className="mt-3 rounded-xl bg-orange-50 p-3 text-[11px] text-[var(--text-2)]">
            <p>积分消费需先设置支付密码</p>
            <Link
              to={APP_ROUTES.paymentPassword}
              state={{ from: APP_ROUTES.points }}
              className="mt-1 inline-block font-semibold text-brand underline"
            >
              去设置
            </Link>
          </div>
        ) : passwordSet ? (
          <div className="mt-3">
            <label className="text-[11px] text-[var(--text-2)]" htmlFor="redeem-password">
              支付密码
            </label>
            <input
              id="redeem-password"
              type="password"
              inputMode="numeric"
              pattern="[0-9]*"
              maxLength={6}
              autoComplete="off"
              value={pin}
              onChange={(event) => onPinChange(event.target.value.replace(/\D/g, "").slice(0, 6))}
              placeholder="请输入 6 位数字支付密码"
              className="mt-1.5 w-full rounded-xl border border-black/10 bg-[var(--bg-muted,#f7f7f9)] px-3 py-2.5 text-center font-num text-base tracking-[0.4em] outline-none placeholder:font-sans placeholder:text-sm placeholder:tracking-normal focus:border-brand"
            />
            {paymentStatus?.locked ? (
              <p className="mt-1.5 text-[11px] text-red-500">支付密码已锁定，请 15 分钟后再试</p>
            ) : null}
          </div>
        ) : null}
        {error ? <p className="mt-2 text-center text-[11px] text-red-500">{error}</p> : null}
        <div className="mt-4 flex gap-3">
          <button
            type="button"
            onClick={onCancel}
            className="flex-1 rounded-full border border-black/10 py-2.5 text-sm text-[var(--text-2)]"
          >
            再想想
          </button>
          {passwordMissing ? (
            <Link
              to={APP_ROUTES.paymentPassword}
              state={{ from: APP_ROUTES.points }}
              className="flex-1 rounded-full bg-brand-gradient py-2.5 text-center text-sm font-semibold text-white"
            >
              去设置支付密码
            </Link>
          ) : (
            <button
              type="button"
              disabled={!canConfirm}
              onClick={onConfirm}
              className="flex-1 rounded-full bg-brand-gradient py-2.5 text-sm font-semibold text-white disabled:opacity-50"
            >
              {pending ? "兑换中…" : "确认兑换"}
            </button>
          )}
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
  const [pin, setPin] = useState("");
  const [quantity, setQuantity] = useState(1);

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
  const passwordStatusQuery = useQuery({
    queryKey: ["payment-password"],
    queryFn: fetchPaymentPasswordStatus,
    enabled: Boolean(token),
  });
  const redeemMutation = useMutation({
    mutationFn: (vars: { id: string; quantity: number; pin: string }) =>
      redeemPointsProduct(vars.id, vars.quantity, vars.pin),
    onSuccess: (redemption) => {
      setPin("");
      setConfirming(null);
      setFeedback(
        `已兑换「${redemption.productTitle}」×${redemption.quantity}，扣除 ${formatPoints(redemption.pointsCost)} 积分`,
      );
      void queryClient.invalidateQueries({ queryKey: ["points"] });
    },
    onError: (error) => {
      // 兑换失败后清空密码输入、保留弹层，并按后端 message 展示错误。
      setPin("");
      // 售罄/限兑/余额不足都可能来自过期数据，失败后刷新列表与余额
      void queryClient.invalidateQueries({ queryKey: ["points"] });
      // 未设置/密码错误/锁定后，密码状态（含 locked/lockedUntil）可能已变化
      if (isPaymentPasswordError(error)) {
        void passwordStatusQuery.refetch();
      }
    },
  });

  const balance = accountQuery.data?.balance ?? 0;

  const openRedeemSheet = (product: PointsProductView) => {
    setFeedback(null);
    setPin("");
    setQuantity(1);
    redeemMutation.reset();
    setConfirming(product);
  };

  const closeRedeemSheet = () => {
    redeemMutation.reset();
    setPin("");
    setQuantity(1);
    setConfirming(null);
  };

  return (
    <div className="px-3 pb-28 pt-4">
      <div className="mb-3 flex items-center justify-between">
        <h1 className="text-base font-semibold">积分兑换</h1>
        <span className="text-[11px] text-[var(--text-3)]">积分好物 · 免费兑</span>
      </div>

      <section className="fintech-hero rounded-2xl px-5 py-5 text-white shadow-[var(--shadow-soft)]">
        <span className="absolute right-4 top-4 rounded-full border border-white/20 bg-white/5 px-2 py-0.5 text-[9px] tracking-[0.22em] text-[#f2dfa8]">
          POINTS
        </span>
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
                      已兑 {product.exchanged}/{product.stock} · 每人限 {product.perUserLimit} 份
                    </p>
                    <button
                      type="button"
                      disabled={!token || soldOut}
                      onClick={() => openRedeemSheet(product)}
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

      {token ? (
        <Link
          to={APP_ROUTES.pointsTeam}
          className="mt-5 flex items-center justify-between rounded-2xl bg-white p-4 shadow-[var(--shadow-card)]"
        >
          <span>
            <span className="block text-sm font-semibold">团队明细</span>
            <span className="mt-0.5 block text-[11px] text-[var(--text-3)]">
              查看团队成员的积分兑换记录
            </span>
          </span>
          <span className="text-[var(--text-3)]">›</span>
        </Link>
      ) : null}

      <section className="mt-5">
        <div className="mb-2 flex items-center justify-between">
          <h2 className="text-sm font-semibold">我的兑换</h2>
          <Link to={APP_ROUTES.pointsOrders} className="text-[11px] text-brand">
            积分订单 ›
          </Link>
        </div>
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
          pin={pin}
          onPinChange={setPin}
          quantity={quantity}
          maxQuantity={Math.min(
            Math.max(confirming.stock - confirming.exchanged, 0),
            Math.max(confirming.perUserLimit - confirming.redeemedByMe, 0),
          )}
          onQuantityChange={setQuantity}
          paymentStatus={passwordStatusQuery.data}
          paymentStatusLoading={passwordStatusQuery.isLoading}
          paymentStatusError={passwordStatusQuery.isError}
          onRetryPaymentStatus={() => void passwordStatusQuery.refetch()}
          onCancel={closeRedeemSheet}
          onConfirm={() => {
            if (!isValidPaymentPassword(pin)) return;
            redeemMutation.mutate({ id: confirming.id, quantity, pin });
          }}
        />
      ) : null}
    </div>
  );
}
