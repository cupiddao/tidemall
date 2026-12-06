import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Link, useSearchParams } from "react-router-dom";
import { countdown, formatUsdt } from "@tidemall/shared";
import { useSessionToken } from "../lib/session";
import { cancelOrder, listOrders } from "../lib/shop";

const STATUS_LABELS: Record<string, { label: string; tone: string }> = {
  AWAITING_PAYMENT: { label: "待付款", tone: "text-price" },
  PAID: { label: "待发货", tone: "text-brand" },
  FULFILLING: { label: "备货中", tone: "text-brand" },
  SHIPPED: { label: "待收货", tone: "text-brand" },
  COMPLETED: { label: "已完成", tone: "text-[var(--text-3)]" },
  AFTER_SALE: { label: "售后中", tone: "text-price" },
  REFUNDING: { label: "退款中", tone: "text-price" },
  REFUNDED: { label: "已退款", tone: "text-[var(--text-3)]" },
  CLOSED: { label: "已关闭", tone: "text-[var(--text-3)]" },
};

export default function Orders() {
  const token = useSessionToken();
  const queryClient = useQueryClient();
  const [searchParams] = useSearchParams();
  const statusFilter = searchParams.get("status") ?? undefined;
  const ordersQuery = useQuery({
    queryKey: ["orders", statusFilter ?? "ALL"],
    queryFn: () => listOrders(statusFilter, 1, 20),
    enabled: Boolean(token),
  });
  const cancelMutation = useMutation({
    mutationFn: cancelOrder,
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ["orders"] }),
  });

  if (!token) {
    return (
      <div className="px-4 pt-10 text-center">
        <p className="text-sm text-[var(--text-2)]">登录后查看订单</p>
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

  const title = statusFilter ? (STATUS_LABELS[statusFilter]?.label ?? "我的订单") : "我的订单";

  return (
    <div className="px-3 pt-4">
      <div className="mb-3 flex items-center justify-between">
        <Link to="/me" className="text-sm text-[var(--text-2)]">
          ‹ 返回
        </Link>
        <h1 className="text-base font-semibold">{title}</h1>
        <Link to="/points/orders" className="text-xs text-brand">积分订单 ›</Link>
      </div>

      {ordersQuery.isLoading ? (
        <p className="py-10 text-center text-sm text-[var(--text-3)]">加载中…</p>
      ) : ordersQuery.isError ? (
        <p className="py-10 text-center text-sm text-[var(--text-3)]">订单加载失败，请稍后重试</p>
      ) : !ordersQuery.data?.items.length ? (
        <div className="py-16 text-center">
          <p className="text-sm text-[var(--text-3)]">还没有订单</p>
          <Link to="/" className="mt-3 inline-block rounded-full bg-brand px-5 py-2 text-sm text-white">
            去逛逛
          </Link>
        </div>
      ) : (
        <div className="space-y-2">
          {ordersQuery.data.items.map((order) => {
            const status = STATUS_LABELS[order.status] ?? { label: order.status, tone: "text-[var(--text-3)]" };
            const awaiting = order.status === "AWAITING_PAYMENT";
            return (
              <article key={order.id} className="rounded-2xl bg-white p-4 shadow-[var(--shadow-card)]">
                <header className="flex items-center justify-between text-xs">
                  <Link to={`/orders/${order.orderNo}`} className="text-[var(--text-3)]">
                    {order.orderNo}
                  </Link>
                  <span className={status.tone}>{status.label}</span>
                </header>
                <p className="mt-2 text-sm">
                  {order.itemCount} 件商品 · {new Date(order.createdAt).toLocaleString()}
                </p>
                <footer className="mt-3 flex items-end justify-between border-t border-dashed border-black/10 pt-3">
                  <div>
                    <p className="text-[11px] text-[var(--text-3)]">
                      {awaiting ? `剩余 ${countdown(order.paymentDeadline)} 自动关闭` : "USDT 托管交易"}
                    </p>
                    <p className="text-base font-bold text-price">{formatUsdt(order.totalMinor)}</p>
                  </div>
                  {awaiting ? (
                    <div className="flex gap-2">
                      <button
                        type="button"
                        disabled={cancelMutation.isPending}
                        onClick={() => cancelMutation.mutate(order.orderNo)}
                        className="rounded-full border border-gray-300 px-3 py-1 text-xs text-[var(--text-2)] disabled:opacity-50"
                      >
                        取消订单
                      </button>
                      <Link
                        to={`/pay/${order.orderNo}`}
                        className="rounded-full bg-brand px-3 py-1 text-xs text-white"
                      >
                        去支付
                      </Link>
                    </div>
                  ) : null}
                </footer>
              </article>
            );
          })}
        </div>
      )}
    </div>
  );
}
