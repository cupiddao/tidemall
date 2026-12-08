import { useState } from "react";
import { Link } from "react-router-dom";
import { createPortal } from "react-dom";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { APP_ROUTES } from "./appRoutes";
import { assetUrl } from "../lib/assets";
import { fetchPaymentPasswordStatus, isValidPaymentPassword } from "../lib/payment-password";
import {
  catalogPointsPrice,
  redeemCatalogProduct,
  usePointsRate,
  type CatalogRedemptionView,
} from "../lib/points";
import { useSessionToken } from "../lib/session";

function formatPoints(value: number): string {
  return value.toLocaleString("zh-CN");
}

/** 商城商品积分下单弹层：只扣积分并生成兑换记录，不生成订单。 */
export function CatalogRedeemDialog({
  spuId,
  skuId,
  title,
  skuTitle,
  coverUrl,
  unitPriceMinor,
  maxQuantity,
  onClose,
  onSuccess,
}: {
  spuId: string;
  skuId: string;
  title: string;
  skuTitle?: string;
  coverUrl?: string | null;
  unitPriceMinor: number;
  maxQuantity: number;
  onClose: () => void;
  onSuccess?: (redemption: CatalogRedemptionView) => void;
}) {
  const token = useSessionToken();
  const queryClient = useQueryClient();
  const rateQuery = usePointsRate();
  const [quantity, setQuantity] = useState(1);
  const [quantityText, setQuantityText] = useState("1");
  const [pin, setPin] = useState("");
  const passwordStatusQuery = useQuery({
    queryKey: ["payment-password"],
    queryFn: fetchPaymentPasswordStatus,
    enabled: Boolean(token),
  });
  const mutation = useMutation({
    mutationFn: (vars: { quantity: number; pin: string }) =>
      redeemCatalogProduct({ spuId, skuId, quantity: vars.quantity, paymentPassword: vars.pin }),
    onSuccess: (redemption) => {
      setPin("");
      void queryClient.invalidateQueries({ queryKey: ["points"] });
      onSuccess?.(redemption);
      onClose();
    },
    onError: () => {
      setPin("");
      void queryClient.invalidateQueries({ queryKey: ["points"] });
      void passwordStatusQuery.refetch();
    },
  });

  const limit = Math.min(Math.max(maxQuantity, 1), 1_000_000);
  const unitPoints = catalogPointsPrice(unitPriceMinor, rateQuery.data?.pointsPerUsdt ?? 100);
  const totalPoints = unitPoints * quantity;
  const passwordSet = passwordStatusQuery.data?.set === true;
  const passwordMissing = passwordStatusQuery.data?.set === false;
  const canConfirm = passwordSet && isValidPaymentPassword(pin) && !mutation.isPending;

  function applyQuantity(next: number) {
    const clamped = Math.min(Math.max(next, 1), limit);
    setQuantity(clamped);
    setQuantityText(String(clamped));
  }

  function handleQuantityInput(text: string) {
    const digits = text.replace(/\D/g, "").slice(0, 7);
    setQuantityText(digits);
    const parsed = Number.parseInt(digits, 10);
    if (!Number.isNaN(parsed) && parsed >= 1) {
      setQuantity(Math.min(parsed, limit));
    }
  }
  const error = mutation.isError && mutation.error instanceof Error ? mutation.error.message : null;

  return createPortal(
    <div className="fixed inset-0 z-40 flex items-end bg-black/40" onClick={onClose}>
      <div
        className="w-full rounded-t-3xl bg-white p-5 pb-8 shadow-[0_-8px_30px_rgba(0,0,0,0.18)]"
        onClick={(event) => event.stopPropagation()}
      >
        <p className="text-base font-semibold">积分下单</p>
        <div className="mt-4 flex items-center gap-3">
          <img
            src={assetUrl(coverUrl)}
            alt={title}
            className="h-16 w-16 rounded-xl object-cover"
          />
          <div className="flex-1">
            <p className="line-clamp-2 text-sm font-medium">{title}</p>
            <p className="mt-1 text-[11px] text-[var(--text-3)]">{skuTitle || "默认规格"}</p>
          </div>
          <div className="text-right">
            <p className="font-num text-sm font-bold text-price">{formatPoints(unitPoints)} 积分/件</p>
            <p className="mt-0.5 text-[10px] text-[var(--text-3)]">无需 USDT</p>
          </div>
        </div>
        <div className="mt-4 flex items-center justify-between rounded-xl bg-[var(--bg-muted,#f7f7f9)] px-3 py-2">
          <span className="text-[11px] text-[var(--text-2)]">下单数量（最多 {limit} 件）</span>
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
              disabled={quantity >= limit}
              onClick={() => applyQuantity(quantity + 1)}
              className="flex h-7 w-7 items-center justify-center rounded-full border border-black/10 bg-white text-base leading-none text-[var(--text-2)] disabled:opacity-40"
            >
              +
            </button>
          </div>
        </div>
        <div className="mt-3 flex items-center justify-between rounded-xl bg-[var(--gold-soft)] px-3 py-2 text-[11px]">
          <span className="text-[var(--text-2)]">合计消耗</span>
          <span className="font-num text-base font-bold text-price">
            {formatPoints(totalPoints)} 积分
          </span>
        </div>
        {passwordStatusQuery.isLoading ? (
          <p className="mt-3 text-center text-[11px] text-[var(--text-3)]">支付密码状态加载中…</p>
        ) : passwordMissing ? (
          <div className="mt-3 rounded-xl bg-[var(--brand-soft)] p-3 text-[11px] text-[var(--text-2)]">
            <p>积分下单需先设置支付密码</p>
            <Link
              to={APP_ROUTES.paymentPassword}
              className="mt-1 inline-block font-semibold text-brand underline"
            >
              去设置
            </Link>
          </div>
        ) : passwordSet ? (
          <input
            type="password"
            inputMode="numeric"
            maxLength={6}
            autoComplete="off"
            value={pin}
            onChange={(event) => setPin(event.target.value.replace(/\D/g, "").slice(0, 6))}
            placeholder="请输入 6 位数字支付密码"
            className="mt-3 w-full rounded-xl border border-black/10 bg-[var(--bg-muted,#f7f7f9)] px-3 py-2.5 text-center font-num text-base tracking-[0.4em] outline-none placeholder:font-sans placeholder:text-sm placeholder:tracking-normal focus:border-brand"
          />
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
          <button
            type="button"
            disabled={!canConfirm}
            onClick={() => mutation.mutate({ quantity, pin })}
            className="flex-1 rounded-full bg-brand-gradient py-2.5 text-sm font-semibold text-white disabled:opacity-50"
          >
            {mutation.isPending ? "提交中…" : "确认下单"}
          </button>
        </div>
      </div>
    </div>,
    document.body,
  );
}
