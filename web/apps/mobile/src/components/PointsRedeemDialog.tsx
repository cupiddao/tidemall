import { useState } from "react";
import { createPortal } from "react-dom";
import { Link } from "react-router-dom";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ApiError } from "@tidemall/shared";
import { APP_ROUTES } from "./appRoutes";
import { assetUrl } from "../lib/assets";
import { fetchPaymentPasswordStatus, isValidPaymentPassword } from "../lib/payment-password";
import {
  fetchPointsAccount,
  redeemPointsProduct,
  type PointsProductView,
  type PointsRedemptionView,
} from "../lib/points";
import { useSessionToken } from "../lib/session";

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

/**
 * 积分商品兑换弹层：数量步进 + 支付密码校验，积分页与首页共用。
 * 成功后自动刷新 ["points"] 查询并回调 onSuccess。
 */
export function PointsRedeemDialog({
  product,
  onClose,
  onSuccess,
  fromPath = APP_ROUTES.points,
}: {
  product: PointsProductView;
  onClose: () => void;
  onSuccess?: (redemption: PointsRedemptionView) => void;
  fromPath?: string;
}) {
  const token = useSessionToken();
  const queryClient = useQueryClient();
  const [pin, setPin] = useState("");
  const [quantity, setQuantity] = useState(1);
  const [quantityText, setQuantityText] = useState("1");

  const accountQuery = useQuery({
    queryKey: ["points", "account"],
    queryFn: fetchPointsAccount,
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
      void queryClient.invalidateQueries({ queryKey: ["points"] });
      onSuccess?.(redemption);
      onClose();
    },
    onError: (error) => {
      setPin("");
      // 售罄/限兑/余额不足可能来自过期数据，失败后刷新列表与余额
      void queryClient.invalidateQueries({ queryKey: ["points"] });
      if (isPaymentPasswordError(error)) {
        void passwordStatusQuery.refetch();
      }
    },
  });

  const balance = accountQuery.data?.balance ?? 0;
  const maxQuantity = Math.min(
    Math.max(product.stock - product.exchanged, 0),
    Math.max(product.perUserLimit - product.redeemedByMe, 0),
  );
  const totalPoints = product.pointsPrice * quantity;
  const after = balance - totalPoints;
  const passwordSet = passwordStatusQuery.data?.set === true;
  const passwordMissing = passwordStatusQuery.data?.set === false;
  const pinReady = isValidPaymentPassword(pin);
  const canConfirm = passwordSet && pinReady && !redeemMutation.isPending && maxQuantity > 0;
  const error = redeemMutation.isError && redeemMutation.error instanceof Error
    ? redeemMutation.error.message
    : null;

  function applyQuantity(next: number) {
    const clamped = Math.min(Math.max(next, 1), Math.max(maxQuantity, 1));
    setQuantity(clamped);
    setQuantityText(String(clamped));
  }

  function handleQuantityInput(text: string) {
    const digits = text.replace(/\D/g, "").slice(0, 7);
    setQuantityText(digits);
    const parsed = Number.parseInt(digits, 10);
    if (!Number.isNaN(parsed) && parsed >= 1) {
      setQuantity(Math.min(parsed, Math.max(maxQuantity, 1)));
    }
  }

  return createPortal(
    <div className="fixed inset-0 z-40 flex items-end bg-black/40" onClick={onClose}>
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
            <p className="font-num text-sm font-bold text-price">
              {formatPoints(product.pointsPrice)} 积分/份
            </p>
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
              onClick={() => applyQuantity(quantity - 1)}
              className="flex h-7 w-7 items-center justify-center rounded-full border border-black/10 bg-white text-base leading-none text-[var(--text-2)] disabled:opacity-40"
            >
              −
            </button>
            <input
              type="text"
              inputMode="numeric"
              aria-label="兑换数量"
              value={quantityText}
              onChange={(event) => handleQuantityInput(event.target.value)}
              onBlur={() => applyQuantity(Number.parseInt(quantityText, 10))}
              className="font-num h-8 w-24 rounded-lg border border-black/10 bg-white px-1 text-center text-base font-semibold outline-none focus:border-brand"
            />
            <button
              type="button"
              aria-label="增加数量"
              disabled={quantity >= maxQuantity}
              onClick={() => applyQuantity(quantity + 1)}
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
        {passwordStatusQuery.isLoading ? (
          <p className="mt-3 text-center text-[11px] text-[var(--text-3)]">支付密码状态加载中…</p>
        ) : passwordStatusQuery.isError ? (
          <p className="mt-3 text-center text-[11px] text-red-500">
            支付密码状态加载失败
            <button
              type="button"
              className="ml-1 underline"
              onClick={() => void passwordStatusQuery.refetch()}
            >
              重试
            </button>
          </p>
        ) : passwordMissing ? (
          <div className="mt-3 rounded-xl bg-[var(--brand-soft)] p-3 text-[11px] text-[var(--text-2)]">
            <p>积分消费需先设置支付密码</p>
            <Link
              to={APP_ROUTES.paymentPassword}
              state={{ from: fromPath }}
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
              onChange={(event) => setPin(event.target.value.replace(/\D/g, "").slice(0, 6))}
              placeholder="请输入 6 位数字支付密码"
              className="mt-1.5 w-full rounded-xl border border-black/10 bg-[var(--bg-muted,#f7f7f9)] px-3 py-2.5 text-center font-num text-base tracking-[0.4em] outline-none placeholder:font-sans placeholder:text-sm placeholder:tracking-normal focus:border-brand"
            />
            {passwordStatusQuery.data?.locked ? (
              <p className="mt-1.5 text-[11px] text-red-500">支付密码已锁定，请 15 分钟后再试</p>
            ) : null}
          </div>
        ) : null}
        {error ? <p className="mt-2 text-center text-[11px] text-red-500">{error}</p> : null}
        <div className="mt-4 flex gap-3">
          <button
            type="button"
            onClick={onClose}
            className="flex-1 rounded-full border border-black/10 py-2.5 text-sm text-[var(--text-2)]"
          >
            再想想
          </button>
          {passwordMissing ? (
            <Link
              to={APP_ROUTES.paymentPassword}
              state={{ from: fromPath }}
              className="flex-1 rounded-full bg-brand-gradient py-2.5 text-center text-sm font-semibold text-white"
            >
              去设置支付密码
            </Link>
          ) : (
            <button
              type="button"
              disabled={!canConfirm}
              onClick={() => {
                if (!isValidPaymentPassword(pin)) return;
                redeemMutation.mutate({ id: product.id, quantity, pin });
              }}
              className="flex-1 rounded-full bg-brand-gradient py-2.5 text-sm font-semibold text-white disabled:opacity-50"
            >
              {redeemMutation.isPending ? "兑换中…" : "确认兑换"}
            </button>
          )}
        </div>
      </div>
    </div>,
    document.body,
  );
}
