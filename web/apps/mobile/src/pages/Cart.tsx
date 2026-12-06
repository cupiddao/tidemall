import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Link } from "react-router-dom";
import { formatUsdt } from "@tidemall/shared";
import { useSessionToken } from "../lib/session";
import {
  getCart,
  removeCartItem,
  selectCartItem,
  updateCartQty,
  type CartItemView,
  type CartView,
} from "../lib/shop";

export default function Cart() {
  const token = useSessionToken();
  const queryClient = useQueryClient();
  const cartQuery = useQuery({ queryKey: ["cart"], queryFn: getCart, enabled: Boolean(token) });

  const applyCart = (view: CartView) => queryClient.setQueryData(["cart"], view);
  const qtyMutation = useMutation({
    mutationFn: ({ id, qty }: { id: string; qty: number }) => updateCartQty(id, qty),
    onSuccess: applyCart,
  });
  const removeMutation = useMutation({ mutationFn: removeCartItem, onSuccess: applyCart });
  const selectMutation = useMutation({
    mutationFn: ({ id, selected }: { id: string; selected: boolean }) => selectCartItem(id, selected),
    onSuccess: applyCart,
  });

  if (!token) {
    return (
      <div className="px-4 pt-10 text-center">
        <p className="text-sm text-[var(--text-2)]">登录后查看购物车</p>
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

  const cart = cartQuery.data;
  const selectedItems = (cart?.items ?? []).filter((item) => item.selected && item.available);
  const selectedLines = selectedItems.map((item) => ({ skuId: item.skuId, qty: item.qty }));
  const selectedQuantity = selectedItems.reduce((sum, item) => sum + item.qty, 0);
  const busy = qtyMutation.isPending || removeMutation.isPending;

  return (
    <div className="px-3 pt-4">
      <h1 className="mb-3 text-lg font-semibold">购物车</h1>

      {cartQuery.isLoading ? (
        <p className="py-10 text-center text-sm text-[var(--text-3)]">加载中…</p>
      ) : cartQuery.isError ? (
        <p className="py-10 text-center text-sm text-[var(--text-3)]">购物车加载失败，请稍后重试</p>
      ) : !cart?.items.length ? (
        <div className="py-16 text-center">
          <p className="text-sm text-[var(--text-3)]">购物车还是空的</p>
          <Link to="/" className="mt-3 inline-block rounded-full bg-brand px-5 py-2 text-sm text-white">
            去逛逛
          </Link>
        </div>
      ) : (
        <div className="space-y-2">
          {cart.items.map((item) => (
            <CartRow
              key={item.id}
              item={item}
              disabled={busy}
              onToggle={() => selectMutation.mutate({ id: item.id, selected: !item.selected })}
              onQty={(qty) => qtyMutation.mutate({ id: item.id, qty })}
              onRemove={() => removeMutation.mutate(item.id)}
            />
          ))}
        </div>
      )}

      {cart?.items.length ? (
        <div className="fixed inset-x-0 bottom-[calc(var(--tabbar-h)+var(--safe-bottom))] flex items-center justify-between border-t border-black/5 bg-white px-4 py-3">
          <div>
            <span className="text-xs text-[var(--text-3)]">已选 {selectedQuantity} 件</span>
            <span className="ml-2 text-lg font-bold text-price">
              {formatUsdt(cart.selectedSubtotalMinor)}
            </span>
          </div>
          {selectedLines.length ? (
            <Link
              to="/checkout"
              state={{ lines: selectedLines, source: "cart" }}
              className="rounded-full bg-brand px-6 py-2 text-sm font-medium text-white"
            >
              去结算
            </Link>
          ) : (
            <span className="rounded-full bg-gray-200 px-6 py-2 text-sm text-gray-500">去结算</span>
          )}
        </div>
      ) : null}
    </div>
  );
}

function CartRow({
  item,
  disabled,
  onToggle,
  onQty,
  onRemove,
}: {
  item: CartItemView;
  disabled: boolean;
  onToggle: () => void;
  onQty: (qty: number) => void;
  onRemove: () => void;
}) {
  return (
    <div className="flex gap-3 rounded-xl bg-white p-3 shadow-[var(--shadow-card)]">
      <button
        type="button"
        onClick={onToggle}
        aria-label={item.selected ? "取消选择" : "选择"}
        className={`mt-8 flex h-5 w-5 shrink-0 items-center justify-center rounded-full border text-[10px] ${
          item.selected ? "border-brand bg-brand text-white" : "border-gray-300 text-transparent"
        }`}
      >
        ✓
      </button>
      <div className="flex h-20 w-20 shrink-0 items-center justify-center overflow-hidden rounded-lg bg-orange-50 text-3xl">
        {item.imageUrl ? (
          <img src={item.imageUrl} alt={item.spuTitle ?? "商品"} className="h-full w-full object-cover" />
        ) : (
          "🛍️"
        )}
      </div>
      <div className="flex flex-1 flex-col justify-between">
        <div>
          <p className="line-clamp-2 text-[13px]">{item.spuTitle ?? "商品已下架"}</p>
          <p className="mt-0.5 text-[11px] text-[var(--text-3)]">{item.skuTitle ?? ""}</p>
          {!item.available ? (
            <p className="mt-1 text-[11px] text-red-500">{item.unavailableReason ?? "暂不可售"}</p>
          ) : null}
        </div>
        <div className="flex items-center justify-between">
          <span className="font-bold text-price">{formatUsdt(item.priceMinor)}</span>
          <div className="flex items-center gap-2">
            <button
              type="button"
              disabled={disabled || item.qty <= 1}
              onClick={() => onQty(item.qty - 1)}
              className="h-6 w-6 rounded-full bg-[var(--bg-page)] text-sm disabled:opacity-40"
            >
              −
            </button>
            <span className="min-w-4 text-center text-xs">{item.qty}</span>
            <button
              type="button"
              disabled={disabled || item.qty >= 99}
              onClick={() => onQty(item.qty + 1)}
              className="h-6 w-6 rounded-full bg-[var(--bg-page)] text-sm disabled:opacity-40"
            >
              +
            </button>
            <button
              type="button"
              disabled={disabled}
              onClick={onRemove}
              className="ml-1 text-[11px] text-[var(--text-3)]"
            >
              删除
            </button>
          </div>
        </div>
      </div>
    </div>
  );
}
